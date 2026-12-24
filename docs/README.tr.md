# 🔒 haze-kiosk

[🇬🇧 English](../README.md)

Android tableti ya da telefonu kendi ana ekranınıza ve seçtiğiniz birkaç uygulamaya kilitler.

Uygulamanız çıkılamayan ana ekran olur. Tarayıcı, kamera ve listenizdeki uygulamalar açılır, başkası açılmaz. Tablet
yeniden başlayınca kilit kendiliğinden geri gelir.

[![Kilitli tabletteki orb açılır, konuşan hologram Haze'e dönüşür](images/haze-speaking.webp)](your-own.tr.md)

Nereye kadar gidebileceği: bu kütüphaneyle kilitlenmiş bir tablette kendi asistanımız Haze. Böyle bir
hologramı [kendi videonuzdan yapabilirsiniz](hologram.tr.md); Haze'in kendi yüzü ve sesi kütüphanede yok.

Bugün hazır gelen ise şu örnek uygulama:

![Örnek ana ekran düşünüyor, sonra saati söylüyor](images/face.webp)

| Düşünüyor | Konuşuyor | Dikey |
|---|---|---|
| ![Düşünüyor](images/thinking.webp) | ![Konuşuyor](images/speaking.webp) | ![Dikey](images/upright.webp) |

Cihazın dili Türkçeyse Türkçe yazar ve konuşur. Yüz kodla çizilir, kimseye ait
değildir.

## Kimler için

- Duvarda, masada ya da dükkânda duran ve yalnızca birkaç iş yapması gereken bir tabletiniz ya da telefonunuz var
- Kilidi yönetim servisi ve hesap olmadan, bilgisayardan açıp kapatmak istiyorsunuz
- Cihazı bir kez sıfırlayabilirsiniz: Android bu yetkiyi yalnızca hesap eklenmemiş cihazda verir

## Kurulum

**[Adım adım rehber](setup.tr.md)**: hangi cihazlarda olur, ayarlardan ne açılır, nasıl kilitlenir, nasıl çıkılır ve nasıl
tamamen silinir. Hazır bir örnek uygulama kullanır, kod gerekmez.

## Kendi uygulamanızda

Android 9 ve üstü; uygulamanız Android 8'i destekleyebilir, orada kilit kapalı kalır. `settings.gradle` dosyasına
`ivy` bölümünü ekleyin:

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        ivy {
            url = uri("https://github.com/yarimbyte/haze-kiosk/releases/download")
            patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("io.github.yarimbyte", "haze-kiosk") }
        }
    }
}
```

Uygulamanızın `build.gradle` dosyasına (ikisi de Kotlin'de, yani `.gradle.kts` dosyasında aynen yazılır):

```groovy
dependencies {
    implementation("io.github.yarimbyte:haze-kiosk:0.3.1@aar")
}
```

`AndroidManifest.xml` dosyasında uygulamanızın bir ekranını ana ekran olarak tanıtın:

```xml
<activity
    android:name=".HomeActivity"
    android:exported="true"
    android:launchMode="singleTask">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.HOME" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>
```

O ekran her öne geldiğinde kilidi başlatın:

```java
@Override
protected void onResume() {
    super.onResume();
    Kiosk.enter(this);
}
```

Başka neyin açılacağını `res/values/kiosk.xml` dosyasına yazın. Bu örnek Ayarlar'a izin verir:

```xml
<resources>
    <string-array name="kiosk_allowed" translatable="false">
        <item>com.android.settings</item>
    </string-array>
</resources>
```

Örnekteki yüz kütüphanenin bir parçasıdır. Uygulamanız ona ne yaptığını söyler (`IDLE`, `LISTENING`, `THINKING` ya da
`SPEAKING`); sesin yüksekliğini biliyorsa `setLevel` ile onu da verir:

```xml
<io.github.yarimbyte.kiosk.FaceView
    android:id="@+id/face"
    android:layout_width="match_parent"
    android:layout_height="match_parent" />
```

```java
face.setState(FaceView.State.THINKING);
```

Aynı yüzün yerine gerçek bir yüzün hologramı da gelebilir: **[Konuşan hologram](hologram.tr.md)** onu kendi videonuzdan nasıl
yapacağınızı, nasıl ses vereceğinizi ve nasıl gülümsediğini anlatır.

Sonra [rehberi](setup.tr.md) kendi uygulamanızın dosyası ve adıyla izleyin. [sample](../sample) bunların hepsinin içinde
olduğu en küçük uygulamadır.

**[Örnekten kendinizinkine](your-own.tr.md)** nereye kadar gidebileceğini, bu kütüphaneyle çalışan kendi asistanımız Haze'in
fotoğraflarıyla gösterir ve oraya nasıl gelineceğini anlatır: kendi görseliniz, kendi asistanınız, kendi sesiniz.

## Komutlar

Adı `com.example.wall` olan uygulama için:

```sh
adb shell am broadcast -n com.example.wall/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.ON
```

Aynı komutun sonu değişir. Her biri kilidin durumunu yazar.

| Son | Ne yapar |
|---|---|
| `ON` | Kilitler. `--es allow "com.example.one,com.example.two"` başka uygulamaları da açar |
| `OFF` | Kilidi kaldırır; uygulama cihaz sahibi kalır |
| `STATUS` | Hiçbir şeyi değiştirmez |
| `RELEASE` | Kilidi kaldırır ve cihazı geri verir; uygulama yeniden silinebilir |

`Kiosk.turnOn`, `turnOff` ve `release` aynısını kendi kodunuzdan yapar.

## Ayarlar

| Kaynak | Varsayılan | Anlamı |
|---|---|---|
| `kiosk_allowed` | boş | Uygulamanız dışında açılan paket adları |
| `kiosk_browser` | `true` | Varsayılan tarayıcı açılır |
| `kiosk_camera` | `true` | Varsayılan kamera açılır |
| `kiosk_lock_screen` | `true` | Android'in kendi kilit ekranı görünsün mü; `false` ise ekran açılınca doğrudan ana ekran gelir. PIN'li cihazda kilit ekranı kalır |
| `kiosk_vpn` | boş | Açılan ve yeniden başlayınca Android'in bağladığı VPN uygulaması |

## Bilmekte yarar var

- **Tablette çıkış yolu yoktur.** Tabletin kablosuna güvendiği bir bilgisayar bulundurun ve Android'in sorusunda "Her
  zaman izin ver"i seçin. Soru kilitliyken de açılır.
- **Ayarlar'a izin vermek kilidi gevşetir.** Tableti eline alan ağı değiştirebilir ya da tableti sıfırlayabilir.
- **Kilitliyken bildirimler ve son uygulamalar gizlidir.** Ana ekran düğmesi ve güç menüsü kalır.
- **Güvenli mod uygulamanız olmadan başlar**, yani kilit de olmaz.
- **Hologramın ağzı Android 13 ister.** Daha eskisinde kımıldar ve göz kırpar, ağzı kapalı durur.
- **Ağız yalnızca sesin yüksekliğini bilirse az açılır**; Android'in kendi sesinde böyledir. [Harfleri ve
  sürelerini](hologram.tr.md#konuşturun) de verirseniz ağız onların şeklini alır.
- **Hologram yapma adımı henüz kamerayla çekilmiş bir insan videosunda denenmedi**, yalnızca bilgisayarda üretilmiş
  videolarla denendi. Sizinkinde sorun çıkarsa issue açın.
- **Ağ bağlantısı açmaz** ve hiçbir veri toplamaz.

Android 16 yüklü Galaxy Tab S9 FE+ ile denendi. Başka cihazda denenmedi.

## Katılmak

Bir değişikliğin nasıl girdiğini [CONTRIBUTING.md](../CONTRIBUTING.md), güvenlik sorununun nasıl bildirileceğini
[SECURITY.md](../SECURITY.md), nelerin değiştiğini [CHANGELOG.md](../CHANGELOG.md) anlatır.
[Apache License 2.0](../LICENSE) ile lisanslıdır.

Diğer projeler ve videolar: [yarimbyte](https://github.com/yarimbyte) · [YouTube](https://www.youtube.com/@yarimbyte) · [Instagram](https://www.instagram.com/yarimbyte)
