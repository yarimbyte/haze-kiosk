# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy", "opencv-python-headless", "pillow"]
# ///
"""Make a speaking hologram for haze-kiosk from one clip of a head on black.

    uv run scripts/make-hologram.py <settings.toml> <clip> <out folder> --look
    uv run scripts/make-hologram.py <settings.toml> <clip> <out folder>

``--look`` only writes pictures into the folder to read the settings from; ``docs/hologram.md`` explains them. Without it
the folder becomes the hologram, which goes into the assets of an app:

- ``<loop>/NNN.webp``: the loops, all in one framing. In ``idle`` and ``talk`` the lower face is at rest, because the
  library moves the mouth there; every other loop is an expression and keeps its own mouth;
- ``bends.png``: per picture, in the order of the loops, how far head and shoulders lie from the first one, a small grid
  each: two pictures are bent to one place before one fades into the other;
- ``mouth/closed.webp``, the shut mouth, which the library parts along the line between the lips; ``mouth/open.webp``, an
  open one, of which only the teeth are seen; ``mouth/parts.png``: red the upper teeth, green the lower ones, blue the line
  between the lips; ``mouth/mask.png``: what is laid over the picture;
- ``face/<movement>.png``: how the rest of the face goes along with the mouth, measured in the clip while it talks. Red
  and green are displacements, blue is light and shade;
- ``hologram.json``: where all of it lies, and the scales of what the pictures hold as numbers.
"""

import argparse
import json
import sys
import tomllib
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass
from itertools import pairwise
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

# The library's mouth is made for lips this wide: the clip is scaled until its own are.
LIPS_APART = 112
MOVED = ("idle", "talk")  # the loops whose mouth the library moves
AROUND, BACK = "around", "back"
BROW_LIFT = 3.2
LIVELIER = 1.1  # the expression of the clip, a little stronger
BEND_STEP = 40
FACE_STEP = 2
WIDEST = 8192  # the widest picture every graphics chip takes

Point = tuple[float, float]


@dataclass(frozen=True)
class Loop:
    frames: range
    play: str
    blink: range | None = None
    blink_at: int = 0


class Settings:
    """The settings file, in pixels of the scaled clip. What is not in the file lies at a fixed place around the nose."""

    def __init__(self, path: Path) -> None:
        told = tomllib.loads(path.read_text(encoding="utf-8"))
        face = told["face"]
        (x0, y0), (x1, y1) = face["corners"]
        self.scale = LIPS_APART / float(np.hypot(x1 - x0, y1 - y0))

        def point(value: list[float]) -> tuple[int, int]:
            return round(value[0] * self.scale), round(value[1] * self.scale)

        self.left, self.top, self.width, self.height = (round(v * self.scale) for v in told["framing"])
        self.shoulders = round(told["shoulders"] * self.scale)
        self.fps = told["fps"]
        self.loops = {name: self._loop(name, loop) for name, loop in told["loops"].items()}
        if list(self.loops)[:2] != list(MOVED):
            raise ValueError("[loops] begins with idle and talk")
        self.pose = face["frame"]
        self.nose, self.chin = point(face["nose"]), point(face["chin"])
        self.brows, self.eyes = [point(p) for p in face["brows"]], [point(p) for p in face["eyes"]]
        self.corners, self.lips = [point(p) for p in face["corners"]], [point(p) for p in face["lips"]]
        x, y = self.nose
        middle = round((self.corners[0][1] + self.corners[1][1]) / 2)
        self.upper_face = (x - 130, y - 218, 250, 240)  # brow to nose: what does not move with speech
        self.cut = (x - 124, y - 26, 248, 230)  # the mouth's cut-out: under the nose to below the chin
        self.mouth_edge = ((x, y + 78), (92, 94))  # centre and radii of what is laid over the picture
        # What is brought back to rest in every moved picture: wider than the mouth, so the seam lies on still skin.
        self.jaw = ((x, y + 98), (118, 122))
        self.face = ((x, y + 12), (96, 132))
        self.face_box = (x - 148, y - 172, 296, 368)
        self.around_lips = ((x, middle + 4), (52, 22))
        self.mouth = told.get("mouth", {})

    @staticmethod
    def _loop(name: str, told: dict) -> Loop:
        first, last = told["frames"]
        if told["play"] not in (AROUND, BACK):
            raise ValueError(f'loop {name}: play is "{AROUND}" or "{BACK}"')
        blink = told.get("blink")
        return Loop(
            range(first, last + 1), told["play"], blink and range(blink["frames"][0], blink["frames"][1] + 1), blink["at"] if blink else 0
        )

    def check(self, frames: list[np.ndarray]) -> None:
        numbers = [self.pose, *(n for loop in self.loops.values() for n in (loop.frames[-1], *(loop.blink or ())))]
        numbers += [self.mouth[name] for name in ("resting", "closed", "open") if name in self.mouth]
        if max(numbers) >= len(frames):
            raise ValueError(f"the settings name frame {max(numbers)}, the clip has {len(frames)}: 0 to {len(frames) - 1}")
        for name, loop in self.loops.items():
            length = len(loop.frames) if loop.play == AROUND else max(1, 2 * len(loop.frames) - 2)
            if loop.blink and not 0 <= loop.blink_at <= length - len(loop.blink):
                raise ValueError(f"loop {name}: the blink does not fit; at is 0 to {length - len(loop.blink)}")
        height, width = frames[0].shape
        for x, y, w, h in ((self.left, self.top, self.width, self.height), self.upper_face, self.cut, self.face_box):
            if x < 0 or y < 0 or x + w > width or y + h > height:
                raise ValueError("the face lies too near the edge of the clip, or the framing outside it")


def smooth(low: float, high: float, value: np.ndarray) -> np.ndarray:
    t = np.clip((value - low) / (high - low), 0, 1)
    return t * t * (3 - 2 * t)


def shift(image: np.ndarray, dx: float, dy: float) -> np.ndarray:
    move = np.float32([[1, 0, dx], [0, 1, dy]])
    return cv2.warpAffine(image, move, image.shape[1::-1], borderMode=cv2.BORDER_REPLICATE)


def blinking(still: np.ndarray, blink: np.ndarray, open_eyes: np.ndarray, of: Settings) -> np.ndarray:
    """``still`` with the eyes of ``blink``; ``open_eyes`` is the blink's own first frame, to line the two up."""
    x, y = np.mean(of.eyes, 0).astype(int) - (110, 45)
    w, h = 220, 90
    brow = np.s_[y - 90 : y + 10, x - 20 : x + w + 20]
    window = cv2.createHanningWindow((w + 40, 100), cv2.CV_32F)
    (dx, dy), _ = cv2.phaseCorrelate(still[brow], blink[brow], window)
    aligned = shift(blink, -dx, -dy)
    mask = np.zeros_like(still)
    cv2.ellipse(mask, (x + w // 2, y + h // 2 + 6), (w // 2 - 18, h // 2 - 14), 0, 0, 360, 1, -1)
    mask = cv2.GaussianBlur(mask, (0, 0), 9)
    light = still[y : y + h, x : x + w].mean() / open_eyes[y : y + h, x : x + w].mean()
    return still * (1 - mask) + aligned * light * mask


def pose(frame: np.ndarray, reference: np.ndarray, of: Settings, near: np.ndarray | None = None) -> np.ndarray:
    """The affine move (3x3) from ``reference`` to ``frame`` that lines up the upper face; ``near`` is where the search
    begins, for a head that has turned far."""
    x, y, w, h = of.upper_face
    face = np.s_[y : y + h, x : x + w]
    there = np.array([[1, 0, x], [0, 1, y], [0, 0, 1.0]])
    if near is None:
        window = cv2.createHanningWindow((w, h), cv2.CV_32F)
        (dx, dy), _ = cv2.phaseCorrelate(reference[face], frame[face], window)
        move = np.float32([[1, 0, x + dx], [0, 1, y + dy]])
    else:
        move = np.float32((near @ there)[:2])
    soft, target = cv2.GaussianBlur(frame, (0, 0), 1.5), cv2.GaussianBlur(reference, (0, 0), 1.5)[face]
    steps = (cv2.TERM_CRITERIA_EPS | cv2.TERM_CRITERIA_COUNT, 60, 1e-4)
    _, move = cv2.findTransformECC(target, soft, move, cv2.MOTION_AFFINE, steps, None, 5)
    return np.vstack([move, [0, 0, 1]]) @ np.linalg.inv(there)


def ellipse(shape: tuple[int, int], centre: tuple[int, int], radii: tuple[int, int], soft: float) -> np.ndarray:
    mask = np.zeros(shape, np.float32)
    cv2.ellipse(mask, centre, radii, 0, 0, 360, 1, -1)
    return cv2.GaussianBlur(mask, (0, 0), soft)


def steady(frame: np.ndarray, move: np.ndarray) -> np.ndarray:
    return cv2.warpAffine(frame, move[:2], frame.shape[1::-1], flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP)


def nose_pose(frame: np.ndarray, reference: np.ndarray, of: Settings, near: np.ndarray | None = None) -> np.ndarray:
    """:func:`pose`, moved so that the base of the nose, where the mouth's cut-out begins, lies exactly right: the upper
    face alone leaves it a few pixels off when the head turns."""
    move = pose(frame, reference, of, near)
    x, y = of.nose
    dx, dy = displacement(reference, steady(frame, move))[y - 8 : y + 8, x - 20 : x + 20].mean((0, 1))
    return move @ np.array([[1, 0, dx], [0, 1, dy], [0, 0, 1.0]])


def steadied(values: np.ndarray, weights: np.ndarray, ends: str) -> np.ndarray:
    """Every value of a loop averaged with its neighbours: past its end lies its start (``wrap``), or the way back
    (``reflect``)."""
    weights = weights / weights.sum()
    by = len(weights) // 2
    around = np.pad(values, [(by, by)] + [(0, 0)] * (values.ndim - 1), mode=ends)
    return sum(weight * around[k : k + len(values)] for k, weight in enumerate(weights))


def lower_poses(loop: list[np.ndarray], reference: np.ndarray, ends: str, pool: ThreadPoolExecutor, of: Settings) -> list[np.ndarray]:
    """:func:`nose_pose` of every picture of ``loop``, leaning with the chin: the head turns, and a mouth placed by the
    eyes and the brow alone slides over the face."""
    moves = []
    for frame in loop:
        moves.append(nose_pose(frame, reference, of, moves[-1] if moves else None))
    x, y = of.chin

    def aside(frame: np.ndarray, move: np.ndarray) -> float:
        return float(displacement(reference, steady(frame, move))[y - 10 : y + 6, x - 24 : x + 24, 0].mean())

    chin = np.array(list(pool.map(aside, loop, moves)))
    # The chin has few marks to follow: its neighbours in the loop steady it.
    near = np.exp(-0.5 * (np.arange(-4, 5) / 1.6) ** 2)
    lean = steadied(chin, near, ends) / (of.chin[1] - of.nose[1])
    return [move @ np.array([[1, k, -k * of.nose[1]], [0, 1, 0], [0, 0, 1.0]]) for move, k in zip(moves, lean, strict=True)]


def at_rest(frame: np.ndarray, move: np.ndarray, field: np.ndarray, of: Settings) -> np.ndarray:
    """``frame`` with the lower face where ``field`` (from the reference to the steadied frame) says it rests: the clip's
    own words would move the jaw under the mouth of other words."""
    height, width = frame.shape
    weight = ellipse(frame.shape, *of.jaw, 16)[..., None]
    pull = weight * field
    rows, columns = np.mgrid[0:height, 0:width].astype(np.float32)
    # In the steadied picture every point is taken from where the jaw carried it; then the head's own move is put back.
    back_x, back_y = np.linalg.inv(move)[:2] @ np.stack([columns.ravel(), rows.ravel(), np.ones(width * height)])
    back_x, back_y = (v.reshape(height, width).astype(np.float32) for v in (back_x, back_y))
    dx, dy = (cv2.remap(pull[..., k], back_x, back_y, cv2.INTER_LINEAR) for k in (0, 1))
    from_x = move[0, 0] * dx + move[0, 1] * dy
    from_y = move[1, 0] * dx + move[1, 1] * dy
    return cv2.remap(
        frame, columns + from_x.astype(np.float32), rows + from_y.astype(np.float32), cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE
    )


def lit_as(frame: np.ndarray, move: np.ndarray, resting: np.ndarray, of: Settings) -> np.ndarray:
    """``frame`` with the slow shades of the ``resting`` mouth on its lower face. The light slides over a turning head and
    a smile folds the cheek; the mouth laid over it carries neither, and its edge would show."""
    face = steady(frame, move)
    around = (edge := ellipse(frame.shape, *of.mouth_edge, 9)) * (edge < 0.35) * (edge > 0.02)
    resting = resting * (face * around).sum() / (resting * around).sum()
    other = cv2.GaussianBlur(resting - face, (0, 0), 12) * ellipse(frame.shape, *of.jaw, 16)
    # Beside a narrow face it is dark and stays so.
    return frame + cv2.warpAffine(other, move[:2], frame.shape[::-1], flags=cv2.INTER_LINEAR) * smooth(
        8, 40, cv2.GaussianBlur(frame, (0, 0), 3)
    )


def cut_out(frame: np.ndarray, move: np.ndarray, of: Settings) -> np.ndarray:
    """The mouth of ``frame``, steadied."""
    x, y, w, h = of.cut
    there = (move @ np.array([[1, 0, x], [0, 1, y], [0, 0, 1.0]]))[:2]
    return cv2.warpAffine(frame, there, (w, h), flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP)


def soft_edge(of: Settings) -> np.ndarray:
    (x, y), radii = of.mouth_edge
    left, top, width, height = of.cut
    return ellipse((height, width), (x - left, y - top), radii, 9)


def displacement(a: np.ndarray, b: np.ndarray) -> np.ndarray:
    """How far each pixel of ``a`` lies from the same spot of the face in ``b``. Smoothed well: teeth and lips slide over
    each other, and a field that follows them tears the teeth."""
    flow = cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM)
    flow.setFinestScale(1)
    flow.setPatchSize(12)
    flow.setPatchStride(3)
    a, b = (image.clip(0, 255).astype(np.uint8) for image in (a, b))
    return cv2.GaussianBlur(flow.calc(a, b, None), (0, 0), 5)


def matte(gray: np.ndarray, of: Settings) -> np.ndarray:
    body = (cv2.GaussianBlur(gray, (0, 0), 2) > 14).astype(np.uint8)
    body = cv2.morphologyEx(body, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (31, 31)))
    outlines, _ = cv2.findContours(body, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)
    filled = np.zeros_like(body)
    cv2.drawContours(filled, [max(outlines, key=cv2.contourArea)], -1, 1, -1)
    # The dark cloth beside an arm falls under the threshold: below the shoulders the body is whole from side to side.
    for row in filled[of.shoulders :]:
        inside = np.flatnonzero(row)
        if inside.size:
            row[inside[0] : inside[-1]] = 1
    return cv2.GaussianBlur(filled.astype(np.float32), (0, 0), 4)


def hologram(frame: np.ndarray, body: np.ndarray, of: Settings) -> np.ndarray:
    """RGBA of ``frame`` as light, in the framing. The scan lines are the library's: they stand still while the figure moves."""
    view = np.s_[of.top : of.top + of.height, of.left : of.left + of.width]
    body = body[view]
    fade = 1 - smooth(0.62, 0.98, np.arange(of.height, dtype=np.float32)[:, None] / of.height)
    light = np.clip((frame[view] - 11) / 225, 0, 1) ** 0.9
    light = np.clip(light + 0.12 * cv2.GaussianBlur(light, (0, 0), 9), 0, 1)
    rim = np.clip(cv2.GaussianBlur(body, (0, 0), 3) - cv2.GaussianBlur(body, (0, 0), 9) * 0.55, 0, 1)
    rim = rim * (1 - smooth(0.55, 1.0, cv2.GaussianBlur(body, (0, 0), 5))) * 1.5
    halo = cv2.GaussianBlur(body, (0, 0), 12) * (1 - body) * 0.5
    tone = np.clip(light * 0.9 + rim * 0.16, 0, 1)[..., None]
    dark, middle, bright = (np.float32(c) for c in ((8, 20, 34), (74, 140, 190), (178, 226, 250)))
    colour = np.where(tone < 0.6, dark + (middle - dark) * tone / 0.6, middle + (bright - middle) * (tone - 0.6) / 0.4)
    colour = colour + (np.float32((112, 190, 232)) - colour) * ((1 - body) * 0.45)[..., None]
    alpha = np.clip(np.maximum(body * 0.94, halo * 0.7), 0, 1) * fade
    return np.dstack([colour, alpha * 255]).round().clip(0, 255).astype(np.uint8)


def save_loop(frames: list[np.ndarray], folder: Path, ends: str, of: Settings) -> list[np.ndarray]:
    """The pictures as they are saved."""
    folder.mkdir(parents=True, exist_ok=True)
    # The outline of a single frame trembles; its neighbours steady it.
    mattes = steadied(np.stack([matte(frame, of) for frame in frames]), np.ones(7), ends)

    def one(i: int) -> np.ndarray:
        picture = hologram(frames[i], mattes[i], of)
        Image.fromarray(picture, "RGBA").save(folder / f"{i:03d}.webp", quality=72, alpha_quality=70, method=4)
        return picture

    with ThreadPoolExecutor(8) as pool:
        return list(pool.map(one, range(len(frames))))


def read_clip(clip: Path, of: Settings) -> list[np.ndarray]:
    video = cv2.VideoCapture(str(clip))
    frames = []
    while (read := video.read())[0]:
        gray = cv2.cvtColor(read[1], cv2.COLOR_BGR2GRAY).astype(np.float32)
        if abs(of.scale - 1) > 0.01:
            gray = cv2.resize(gray, None, fx=of.scale, fy=of.scale, interpolation=cv2.INTER_AREA if of.scale < 1 else cv2.INTER_CUBIC)
        frames.append(gray)
    if not frames:
        raise ValueError(f"cannot read {clip}")
    return frames


def along(points: list[Point], of: Settings) -> np.ndarray:
    """A line across the cut-out through ``points``: its row in every column."""
    return np.interp(np.arange(of.cut[2]), *np.transpose(points))


def seam(of: Settings) -> np.ndarray:
    line = np.pad(along(of.mouth["seam"], of), 8, mode="edge")
    near = np.exp(-0.5 * (np.arange(-8, 9) / 2) ** 2)
    return np.convolve(line, near / near.sum(), mode="valid")


def lip_field(width: float, up: float, down: float, jaw: float, of: Settings) -> np.ndarray:
    """What the parted lips themselves move, per pixel of the cut-out: the same movement as in
    ``hologram.agsl``, which is taken off what is measured on the face."""
    rows, columns = np.mgrid[0 : of.cut[3], 0 : of.cut[2]]
    left, right = of.mouth["corners"]
    middle, half = (left + right) / 2, (right - left) / 2
    u, d = (columns - middle) / half, rows - seam(of)[None]
    outside = np.sign(u) * np.exp(-np.maximum(abs(u) - 1, 0) * 2.2)
    dx = width * np.where(abs(u) < 1, u * (1.5 - 0.5 * u * u), outside) * np.exp(-0.5 * (d / 26) ** 2)
    opening = (1 - np.clip(abs(u) / 0.86, 0, 1) ** 2.4) ** 1.15
    chin = np.exp(-0.5 * (np.maximum(abs(columns - middle) - 38, 0) / 30) ** 2)
    far = smooth(0, 38, d)
    lower = down * opening * (1 - far) + jaw * chin * far * (1 - smooth(72, 122, d))
    upper = -up * opening * (1 - smooth(0, 30, -d))
    return np.dstack([dx, np.where(d < 0, upper, lower)])


def spoken_mouth(still: list[np.ndarray], of: Settings) -> np.ndarray:
    """Per steadied picture of the talk: how far the lips are apart, how much wider the mouth and how much lower the chin
    is than in the first, where it is shut. Followed from picture to picture, or a wide mouth would be guessed; each step
    is drawn a little toward the direct way, which takes back the drift."""
    spots = np.float32([*of.corners, *of.lips, of.nose, of.chin])
    top, bottom, left, right = of.nose[1] - 20, of.chin[1] + 62, of.corners[0][0] - 50, of.corners[1][0] + 50
    faces = [picture[top:bottom, left:right].clip(0, 255).astype(np.uint8) for picture in still]

    def flow(pair: tuple[np.ndarray, np.ndarray]) -> np.ndarray:
        search = cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM)
        return cv2.GaussianBlur(search.calc(*pair, None), (0, 0), 2.5)

    def at(field: np.ndarray, marks: np.ndarray) -> np.ndarray:
        near = [(int(np.clip(y - top, 2, bottom - top - 3)), int(np.clip(x - left, 2, right - left - 3))) for x, y in marks]
        return np.array([field[y - 2 : y + 3, x - 2 : x + 3].mean((0, 1)) for y, x in near])

    with ThreadPoolExecutor(8) as pool:
        steps = list(pool.map(flow, pairwise(faces)))
        direct = list(pool.map(flow, ((faces[0], face) for face in faces)))
    marks = [spots]
    for step, whole in zip(steps, direct[1:], strict=True):
        marks.append(0.9 * (marks[-1] + at(step, marks[-1])) + 0.1 * (spots + at(whole, spots)))
    marks = np.array(marks)
    apart = marks[:, 3, 1] - marks[:, 2, 1]
    width = marks[:, 1, 0] - marks[:, 0, 0]
    chin = marks[:, 5, 1] - marks[:, 4, 1]
    return np.stack([apart - apart[0], width - width[0], chin - chin[0]], 1)


def expression(
    talk: list[np.ndarray], moves: list[np.ndarray], reference: np.ndarray, of: Settings
) -> dict[str, tuple[np.ndarray, np.ndarray]]:
    """How the face goes along with the mouth: displacements and light for one pixel of the lips apart (``gap``), of a
    wider mouth (``width``) and of a lower chin (``jaw``), and the raised brows (``brow``)."""
    with ThreadPoolExecutor(8) as pool:
        still = list(pool.map(steady, talk, moves))
        mouth = spoken_mouth(list(pool.map(lambda frame: steady(frame, pose(frame, talk[0], of)), talk)), of)
        rows, columns = np.mgrid[0 : reference.shape[0], 0 : reference.shape[1]].astype(np.float32)

        def measured(picture: np.ndarray, spoken: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
            search = cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_FAST)
            pair = (cv2.GaussianBlur(image, (0, 0), 1).clip(0, 255).astype(np.uint8) for image in (reference, picture))
            field = cv2.GaussianBlur(search.calc(*pair, None), (0, 0), 4)
            unbent = cv2.remap(picture, columns + field[..., 0], rows + field[..., 1], cv2.INTER_LINEAR)
            gap, width, jaw = max(spoken[0], 0), spoken[1], spoken[2]
            x, y, w, h = of.cut
            field[y : y + h, x : x + w] -= lip_field(width / 2, 0.35 * gap, 0.65 * gap, jaw, of)
            return field, cv2.GaussianBlur(unbent - reference, (0, 0), 3)

        fields, shades = (np.stack(part) for part in zip(*pool.map(measured, still, mouth), strict=True))
    # The head turns while it talks: what goes with the turn is kept apart from what goes with the mouth.
    x, y = of.face[0]
    turn = np.array([[*(move @ (x, y, 1))[:2], move[0, 1]] for move in moves])
    turn = (turn - turn.mean(0)) / turn.std(0)
    causes = np.c_[mouth / 10, turn, np.ones(len(mouth))]
    solve = np.linalg.solve(causes.T @ causes + np.diag([1.0] * 6 + [0]), causes.T)[:3]
    face, lips = ellipse(reference.shape, *of.face, 14), ellipse(reference.shape, *of.around_lips, 8)

    def around_the_lips(values: np.ndarray, soft: float) -> np.ndarray:
        # The lips have their own movement: the hole over them is filled from its rim, so nothing tears there.
        known = face * (1 - lips)
        filled = [cv2.GaussianBlur(np.float32(part * known), (0, 0), soft) for part in np.dstack([values]).transpose(2, 0, 1)]
        return np.dstack(filled) / (cv2.GaussianBlur(known, (0, 0), soft) + 0.02)[..., None] * face[..., None]

    light = cv2.GaussianBlur(reference, (0, 0), 3) + 12
    out = {}
    for name, weights in zip(("gap", "width", "jaw"), solve * LIVELIER / 10, strict=True):
        shade = around_the_lips(np.tensordot(weights, shades, 1), 2.5)[..., 0] * (1 - lips) / light
        out[name] = around_the_lips(np.tensordot(weights, fields, 1), 9), shade
    brows = sum(ellipse(reference.shape, brow, (34, 14), 11) for brow in of.brows)
    out["brow"] = np.dstack([0 * brows, -BROW_LIFT * brows]), 0 * brows
    return out


def bend(first: np.ndarray, picture: np.ndarray) -> np.ndarray:
    """The displacement grid from ``first`` to ``picture``."""
    search = cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_FAST)
    a, b = (np.ascontiguousarray((image[..., :3] * (image[..., 3:] / 255)).mean(2).astype(np.uint8)) for image in (first, picture))
    field = cv2.GaussianBlur(search.calc(a, b, None), (0, 0), 14)
    height, width = a.shape
    rows, columns = np.mgrid[0 : height + BEND_STEP : BEND_STEP, 0 : width + BEND_STEP : BEND_STEP]
    return field[rows.clip(0, height - 1), columns.clip(0, width - 1)]


def save_numbers(path: Path, *channels: np.ndarray) -> list[float]:
    """Numbers as a picture, zero in its middle grey. Returns what a full channel stands for."""
    scales = [max(float(abs(channel).max()), 1e-6) for channel in channels]
    whole = [128 + 127 * channel / scale for channel, scale in zip(channels, scales, strict=True)]
    Image.fromarray(np.dstack(whole).round().astype(np.uint8), "RGB").save(path, optimize=True)
    return [round(scale, 5) for scale in scales]


def seam_range(of: Settings) -> tuple[int, int]:
    """What the blue of ``parts.png`` stands for: its lowest row and how many it covers."""
    line = seam(of)
    return int(line.min()) - 1, int(line.max() - line.min()) + 3


def save_mouth(folder: Path, frames: list[np.ndarray], reference: np.ndarray, ring: np.ndarray, of: Settings) -> None:
    folder.mkdir(exist_ok=True)
    x, y, w, h = of.cut
    skin, body = cut_out(reference, np.eye(3), of)[ring].mean(), matte(reference, of)
    for name in ("closed", "open"):
        frame = frames[of.mouth[name]]
        mouth = cut_out(frame, nose_pose(frame, reference, of), of)
        whole = reference.copy()
        whole[y : y + h, x : x + w] = mouth * skin / mouth[ring].mean()
        picture = hologram(whole, body, of)[y - of.top : y - of.top + h, x - of.left : x - of.left + w, :3]
        Image.fromarray(picture, "RGB").save(folder / f"{name}.webp", quality=90, method=6)
    rows, columns = np.mgrid[0:h, 0:w]

    def between(points: list[Point]) -> np.ndarray:
        return np.clip((columns - points[0][0]) / 4, 0, 1) * np.clip((points[-1][0] - columns) / 4, 0, 1)

    high, low = of.mouth["upper_teeth"], of.mouth["lower_teeth"]
    upper = np.clip(along(high, of)[None] - rows + 0.8, 0, 1) * between(high)
    lower = np.clip(rows - along(low, of)[None] + 0.5, 0, 1) * between(low)
    first, covered = seam_range(of)
    line = np.broadcast_to((seam(of) - first) / covered, (h, w))
    parts = (255 * np.dstack([upper, lower, line])).round().astype(np.uint8)
    Image.fromarray(parts, "RGB").save(folder / "parts.png", optimize=True)
    Image.fromarray((255 * soft_edge(of)).round().astype(np.uint8), "L").save(folder / "mask.png", optimize=True)


def open_jaw(frames: list[np.ndarray], reference: np.ndarray, of: Settings) -> float:
    """How much lower the chin is in the open mouth's picture: its lower teeth lie that much too low."""
    frame = frames[of.mouth["open"]]
    x, y = of.chin
    return max(
        0.0, float(displacement(reference, steady(frame, nose_pose(frame, reference, of)))[y - 10 : y + 6, x - 24 : x + 24, 1].mean())
    )


def ruled(picture: np.ndarray, scale: float, step: int, larger: int) -> np.ndarray:
    """``picture`` enlarged, with a line and its number every ``step`` pixels of what the settings are written in."""
    out = cv2.cvtColor(picture.clip(0, 255).astype(np.uint8), cv2.COLOR_GRAY2BGR)
    out = cv2.resize(out, None, fx=larger, fy=larger, interpolation=cv2.INTER_CUBIC)
    for axis, length in ((0, out.shape[1]), (1, out.shape[0])):
        for k, number in enumerate(range(0, int(length / larger / scale) + 1, step)):
            place = round(number * scale * larger)
            ends = ((place, 0), (place, out.shape[0])) if axis == 0 else ((0, place), (out.shape[1], place))
            cv2.line(out, *ends, (90, 160, 60) if k % 5 else (60, 200, 250), 1)
            if k % 5 == 0:
                cv2.putText(
                    out, str(number), (place + 2, 10) if axis == 0 else (2, place - 2), cv2.FONT_HERSHEY_SIMPLEX, 0.4, (60, 200, 250), 1
                )
    return out


def look(frames: list[np.ndarray], folder: Path, of: Settings) -> None:
    """Pictures to read the settings from. Those that need no right setting come first: they are where it is read."""
    folder.mkdir(parents=True, exist_ok=True)
    small = [
        cv2.resize(frame.astype(np.uint8), (150, round(150 * frame.shape[0] / frame.shape[1])), interpolation=cv2.INTER_AREA)
        for frame in frames
    ]
    for number, picture in enumerate(small):
        cv2.putText(picture, str(number), (4, 14), cv2.FONT_HERSHEY_SIMPLEX, 0.45, 255, 1)
    small += [np.zeros_like(small[0])] * (-len(small) % 12)
    sheet = np.vstack([np.hstack(small[i : i + 12]) for i in range(0, len(small), 12)])
    Image.fromarray(sheet).save(folder / "frames.png")
    reference = frames[min(of.pose, len(frames) - 1)]
    Image.fromarray(ruled(reference, of.scale, 10, 2)[..., ::-1]).save(folder / "face.png")
    try:
        of.check(frames)
    except ValueError as e:
        raise ValueError(f"frames.png and face.png are written; closed.png and open.png wait for the settings: {e}") from e
    for name in ("closed", "open"):
        if name in of.mouth:
            frame = frames[of.mouth[name]]
            picture = ruled(cut_out(frame, nose_pose(frame, reference, of), of), 1, 5, 6)
            Image.fromarray(picture[..., ::-1]).save(folder / f"{name}.png")


def pictures_of(loop: Loop, frames: list[np.ndarray], of: Settings) -> tuple[list[np.ndarray], str]:
    """The loop's frames, and how ``numpy.pad`` goes on past their ends."""
    out = [frames[i] for i in loop.frames]
    if not loop.blink:
        return out, "wrap" if loop.play == AROUND else "reflect"
    # A blink is there once in a round, so the way back is saved as well.
    if loop.play == BACK:
        out += out[-2:0:-1]
    for k, number in enumerate(loop.blink):
        out[loop.blink_at + k] = blinking(out[loop.blink_at + k], frames[number], frames[loop.blink[0]], of)
    return out, "wrap"


def make(frames: list[np.ndarray], out: Path, of: Settings) -> None:
    of.check(frames)
    reference = frames[of.pose]
    resting = frames[of.mouth["resting"]]
    resting = steady(resting, nose_pose(resting, reference, of))
    edge = soft_edge(of)
    ring = (edge > 0.02) & (edge < 0.35)
    skin = cut_out(reference, np.eye(3), of)[ring].mean()
    from_mouth = np.array([[1, 0, of.cut[0]], [0, 1, of.cut[1]], [0, 0, 1.0]])
    to_view = np.array([[1, 0, -of.left], [0, 1, -of.top], [0, 0, 1.0]])
    pictures, data = [], []
    for name, told in of.loops.items():
        loop, ends = pictures_of(told, frames, of)
        with ThreadPoolExecutor(8) as pool:
            moves = lower_poses(loop, reference, ends, pool, of)
            still = loop
            if name in MOVED:
                fields = np.stack(list(pool.map(lambda frame, move: displacement(reference, steady(frame, move)), loop, moves)))
                # One picture's field trembles; its neighbours steady it.
                fields = steadied(fields, np.array([1, 2, 1]), ends)
                still = list(pool.map(lambda frame, move, field: at_rest(frame, move, field, of), loop, moves, fields))
                still = list(pool.map(lambda frame, move: lit_as(frame, move, resting, of), still, moves))
        if name == "talk":
            face = expression(loop, moves, reference, of)
        pictures += save_loop(still, out / name, ends, of)
        data.append({
            "name": name,
            "returns": ends == "reflect",
            "moved": name in MOVED,
            "poses": [[round(float(v), 4) for v in (to_view @ move @ from_mouth)[:2].ravel()] for move in moves],
            "gains": [round(float(cut_out(frame, move, of)[ring].mean() / skin), 3) for frame, move in zip(still, moves, strict=True)],
        })  # fmt: skip
    save_mouth(out / "mouth", frames, reference, ring, of)
    with ThreadPoolExecutor(8) as pool:
        bends = np.hstack(list(pool.map(lambda picture: bend(pictures[0], picture), pictures)))
    if bends.shape[1] > WIDEST:
        raise ValueError(f"{len(pictures)} pictures are too many: at most {WIDEST * len(pictures) // bends.shape[1]}")
    bend_scales = save_numbers(out / "bends.png", bends[..., 0], bends[..., 1], 0 * bends[..., 0])
    (out / "face").mkdir(exist_ok=True)
    x, y, w, h = of.face_box
    scales = {}
    for name, (field, shade) in face.items():
        parts = [cv2.resize(np.float32(part[y : y + h, x : x + w]), (w // FACE_STEP, h // FACE_STEP), interpolation=cv2.INTER_AREA)
                 for part in (field[..., 0], field[..., 1], shade)]  # fmt: skip
        scales[name] = save_numbers(out / "face" / f"{name}.png", *parts)
    told = {
        "width": of.width, "height": of.height, "fps": of.fps, "loops": data,
        "bends": {"step": BEND_STEP, "columns": bends.shape[1] // len(pictures), "scale": bend_scales[:2]},
        "mouth": {"size": of.cut[2:], "corners": of.mouth["corners"], "gums": of.mouth["gums"], "seam": seam_range(of),
                  "openJaw": round(open_jaw(frames, reference, of), 2)},
        "face": {"box": [x - of.cut[0], y - of.cut[1], w, h], "step": FACE_STEP, "scales": scales},
    }  # fmt: skip
    (out / "hologram.json").write_text(json.dumps(told, separators=(",", ":")), encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("settings", type=Path)
    parser.add_argument("clip", type=Path)
    parser.add_argument("out", type=Path)
    parser.add_argument("--look", action="store_true", help="only write the pictures to read the settings from")
    told = parser.parse_args()
    try:
        of = Settings(told.settings)
        frames = read_clip(told.clip, of)
        (look if told.look else make)(frames, told.out, of)
    except KeyError as e:
        sys.exit(f"the settings do not say {e}")
    except ValueError as e:
        sys.exit(str(e))


if __name__ == "__main__":
    main()
