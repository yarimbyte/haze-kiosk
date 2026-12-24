# Konuşan hologram

[🇬🇧 English](hologram.md) · [README'ye dön](README.tr.md)

`FaceView`, çizgilerle çizilen yüzün yerine konuşan bir hologram gösterebilir. Nefes alır, göz kırpar, başını çevirir ve ağzını
sese göre oynatır. Hepsi cihazın içinde, yapay zekâ modeli olmadan çalışır.

## Gösterin

[Kendi videonuzdan bir tane yapın](#kendi-videonuzdan-yapın), klasörünü uygulamanızın assets'ine koyun ve adını verin.
Kütüphaneyle hazır bir hologram gelmez.

```java
face.setHologram("hologram");
```

Hologram okunamazsa çizgi yüz kalır. Ağız Android 13 ister; daha eskisinde yüz kımıldar ve göz kırpar, ağzı kapalı durur.

## Konuşturun

`VoicePlayer` cümleyi çalar, dudaklar duyulanı izler. Cümle bir WAV dosyasıdır; Android'in kendi sesi bunu `synthesizeToFile` ile
yazar. Ayrı bir thread'de çalın; `wav` dosyanın baytlarıdır:

```java
face.setState(FaceView.State.SPEAKING);
new Thread(() -> {
    try {
        new VoicePlayer().play(wav);   // cümle bitince döner
    } catch (IOException e) {
        Log.w("Face", "not played", e);
    }
    face.post(() -> face.setState(FaceView.State.IDLE));
}).start();
```

Ağız, sesin yüksekliği kadar açılır. Ses motorunuz harflerini söyleyebiliyorsa ağız onların şeklini alır. Her harfi ve ne kadar
duyulduğunu saniyenin yüzde biri olarak yazın, duraklama `_`:

```java
new VoicePlayer().play(wav, "m7 e10 r6 h4 a12 b6 a12 _20");
```

- Küçük harfler Türkçe okunur; Türkçe yazıldığı gibi söylenir.
- Başka bir dilde ağzın şeklini büyük harfle yazın: ünlüler için `A` `E` `I` `O` `U`, kapalı dudak için `M` (m, b, p), dudağın dişe
  değdiği ses için `F` (f, v), diğer ünsüzler için `N`. İngilizce "hello": `N5 E9 N8 O20`.
- Zamanlar dosyanın içinde de olabilir: örneklerden sonra `ltrs` adlı bir parçada.

`stop()` cümleyi hemen keser. Sonraki cümle için yeni bir `VoicePlayer` oluşturun.

Sesi uygulamanız kendisi çalıyorsa yalnızca yüksekliğini söyleyin: `face.setLevel(0.6f)`.

## İfadeler

```java
face.show("smile");
```

İfade, konuşma ya da düşünme yokken bir kez gösterilir. `smile` ve `surprise`, klibinizin bölümlerine verdiğiniz
adlardır; başka ad da olur. Adı `think` olan, `THINKING` durumunda kendiliğinden gelir.

## Kendi videonuzdan yapın

Kullanma hakkınız olan bir yüz kullanın. Bilgisayarda [uv](https://docs.astral.sh/uv/) gerekir.

**Klip.** Baş ve omuzlar, kameraya bakarak, siyah zeminde, dengeli ışıkta, saniyede 24 kare. Sırası önemsiz şu bölümler gerekir:
ağız kapalı yaklaşık üç saniye sessizlik, ağız kapalı başlayıp biten en az dört saniye konuşma ve her ifade için dinlenirken
başlayıp sonunda öyle kalan bir bölüm.

**Ayarlar.** [`scripts/hologram-example.toml`](../scripts/hologram-example.toml) dosyasını kopyalayın, içindeki sayıların yerine klibinizinkileri
yazın. Sayıları bulmak için betik klibinizin üstüne cetvel çizer:

```sh
uv run scripts/make-hologram.py my.toml my.mp4 look --look
```

| Resim | Ondan ne okunur |
|---|---|
| `frames.png` | Karelerin numaraları: her döngü nerede başlıyor ve bitiyor; ağzın `closed` (kapalı), `resting` (dudaklar az aralık) ve `open` (iki diş sırası da görünür) olduğu birer kare |
| `face.png` | `[face]` altındaki noktalar, `framing` ve `shoulders` |
| `closed.png` | Dudakların köşeleri `corners` ve aralarındaki çizgi `seam` |
| `open.png` | Üst dişlerin alt kenarı `upper_teeth`, alt dişlerin üst kenarı `lower_teeth` ve `gums`: dudağın dişi örttüğü üst ve alt satır |

İlk ikisi her zaman yazılır. Son ikisi ayarlar klibinize uyunca gelir, bu yüzden `[face]` bölümünü doldurunca yeniden çalıştırın;
noktalar doğruysa ağız ortalarında durur.

| Ayar | Ne olduğu |
|---|---|
| `fps` | Klipte saniyede kaç kare olduğu |
| `framing` | Klibin gösterilen bölümü: sol, üst, genişlik, yükseklik |
| `shoulders` | Gövdenin bir kenardan öbürüne boşluksuz uzandığı ilk satır |
| `[face]` altındaki `frame` | Bütün karelerin karşılaştırıldığı kare: ağız kapalı, kameraya bakıyor. `face.png` onu gösterir |
| `brows`, `eyes` | Her kaşın ve her gözün ortası, resimde soldaki önce |
| `nose` | Burnun tabanı, üst dudağın hemen üstü; ağzın yeri buna göre bulunur |
| `[face]` altındaki `corners` | Kapalı ağzın iki köşesi |
| `lips` | Üst dudağın ortası, sonra alt dudağınki |
| `chin` | Çenenin alt kenarı |
| `[loops]` | Önce `idle`, sonra `talk`, ardından kendi adlarınızla ifadeler |

`play = "back"` olan döngü geldiği yoldan geri döner;
`"around"` baştan başlar, sonunun başına uyması gerekir. Sessiz bölümde göz kırpma yoksa başka bölümden alın:
`blink = { frames = [137, 149], at = 30 }`: klibin kareleri ve döngünün, 0'dan sayılan, göz kırpmanın başladığı karesi.

**Hologram.**

```sh
uv run scripts/make-hologram.py my.toml my.mp4 app/src/main/assets/hologram
```
