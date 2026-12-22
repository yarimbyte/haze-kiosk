# Adım adım kurulum

[🇬🇧 English](setup.md) · [README'ye dön](README.tr.md)

Bunu hiç yapmamış biri için. Kod gerekmez: adımlar hazır örnek uygulamayla yapılır. Örnek, sorunca
saati ve şarjı Türkçe söyleyen bir yüzü ve açılabilen uygulamaları gösteren bir ana ekrandır. Yaklaşık yarım saat ayırın.

**Önce bunu okuyun:** Cihaz en başta sıfırlanır ve içindeki her şey silinir. Her gün kullandığınız telefonda yapmayın.

## Hangi cihazlar

| Cihaz | Olur mu? |
|---|---|
| Android tablet, Android 9 ve üstü | Olur. Android 16 yüklü Galaxy Tab S9 FE+ ile denendi |
| Android telefon, Android 9 ve üstü | Adımlar aynı, denenmedi. Aramalar yalnızca telefon uygulamasına izin verirseniz çalar, bkz. [Başka uygulamalar](#başka-uygulamalar) |
| Android TV, Fire tablet, diğer Android cihazlar | Denenmedi. 4. adımdaki kontrol cihazın bunu yapıp yapamadığını söyler |
| Android 8 ve altı | Olmaz |
| iPhone ve iPad | Olmaz. Onların ayarlarında "Güdümlü Erişim"e bakın |

Ayrıca Windows, Mac ya da Linux bilgisayar ve veri taşıyan bir USB kablosu gerekir. Birçok kablo yalnızca şarj eder.

## 1. Cihazı sıfırlayın

1. Fotoğraflarınızı ve dosyalarınızı başka bir yere kopyalayın.
2. Ayarlar > Hesaplar'dan hesaplarınızı kaldırın. Yoksa cihaz sıfırlandıktan sonra eski şifreyi sorar.
3. Ayarlar'da "sıfırla" diye arayıp **Fabrika verilerine sıfırla**'yı seçin. Samsung'da Genel yönetim > Sıfırla altındadır.
4. Cihaz yeniden açılınca Wi-Fi'ye bağlayın. **Google, Samsung ya da başka hesap ve ekran kilidi eklemeyin**, Atla'yı seçin.
   Hesap olan cihazda Android 6. adımı reddeder. Hepsini 7. adımdan sonra ekleyebilirsiniz.

## 2. USB hata ayıklamasını açın

Bilgisayarın cihaza komut göndermesini sağlar.

1. **Yapım numarası**'nı (Build number) bulun ve cihaz geliştirici olduğunuzu söyleyene kadar yedi kez dokunun:

| Marka | Yeri |
|---|---|
| Samsung | Ayarlar > Telefon hakkında ya da Tablet hakkında > Yazılım bilgileri |
| Google Pixel ve çoğu marka | Ayarlar > Telefon hakkında ya da Tablet hakkında |
| Xiaomi | Ayarlar > Telefon hakkında; bunun yerine OS ya da MIUI sürümüne dokunun |
| Bulamadıysanız | Ayarlar'da "yapım" ya da "build" diye arayın |

2. Geri dönüp **Geliştirici seçenekleri**'ni açın. Ayarlar'ın en altında ya da Sistem'in içindedir.
3. **USB hata ayıklaması**'nı açın.

Samsung'da soluk mu görünüyor? Ayarlar > Güvenlik ve gizlilik altındaki **Otomatik Engelleyici**'yi (Auto Blocker) kapatıp
yeniden deneyin.

## 3. Bilgisayarı hazırlayın

1. Bilgisayarınız için [Android'in platform araçlarını](https://developer.android.com/tools/releases/platform-tools) indirin
   ve zip dosyasını klasöre çıkarın.
2. [Sürüm sayfasından](https://github.com/yarimbyte/haze-kiosk/releases) `haze-kiosk-sample-0.2.0.apk` dosyasını indirip
   çıkardığınız `platform-tools` klasörüne, `adb`'nin yanına koyun.
3. O klasörde bir terminal açın. Windows'ta klasörü açın, adres çubuğuna tıklayın, `powershell` yazıp Enter'a basın.

Aşağıdaki komutlar `adb` ile başlar. **PowerShell'de `.\adb`, Mac ve Linux'ta `./adb` yazın.**

## 4. Bağlayın

1. Cihazı kabloyla bağlayın ve ekranını açın.
2. Cihaz USB hata ayıklamasına izin verip vermediğinizi sorar. **Bu bilgisayardan her zaman izin ver**'i işaretleyip izin
   verin.
3. Bağlantıya bakın. Sonunda `device` yazan bir satır doğrudur:

```sh
adb devices
```

4. Cihazın kilitlenebildiğine bakın. Cevap `true` olmalıdır; `false` ise cihaz bunu yapamaz ve sonraki
   adımlar çalışmaz:

```sh
adb shell pm has-feature android.software.device_admin
```

## 5. Uygulamayı yükleyin

```sh
adb install haze-kiosk-sample-0.2.0.apk
```

Cevap `Success` olur.

## 6. Kilitleme yetkisini verin

```sh
adb shell dpm set-device-owner io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskAdmin
```

Cevap `Success: Device owner set` ile başlar. Bu bir kez yapılır.

## 7. Kilitleyin

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.ON
```

Cevapta `owner=true on=true` yazar. Cihazda artık yüz ve düğmeler görünür, başka hiçbir şey açılmaz. Kilidin geri geldiğini
görmek için cihazı bir kez yeniden başlatın.

### Başka uygulamalar

Tarayıcı, kamera ve Ayarlar baştan açılır. Başkalarına izin vermek için önce paket adlarını bulun:

```sh
adb shell pm list packages -3
```

Sonra istediğiniz bütün adları virgülle ayırıp boşluk bırakmadan yazarak yeniden kilitleyin. Yeni liste eskisinin yerine geçer:

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.ON --es allow "com.example.one,com.example.two"
```

Telefonda arama yapılıp alınacaksa telefon uygulamasına da aynı yolla izin verin. Adında çoğunlukla `dialer` geçer; listeyi
`-3` olmadan alınca görünür. Güvenmeden önce bir arama deneyin.

## Çıkmak

Cihazda bunun düğmesi yoktur, kilidin amacı da budur. Çıkış yolu kablodur.

### Bir süreliğine

Cihazı açar, uygulama üzerinde kalır. Yeniden kilitlemek için 7. adımı tekrarlayın:

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.OFF
```

### Tamamen kaldırmak ve silmek

1. Cihazı geri alın. Dosyalarınız, uygulamalarınız ve ayarlarınız kalır:

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.RELEASE
```

2. Uygulamayı silin:

```sh
adb uninstall io.github.yarimbyte.kiosk.sample
```

3. Ana ekran düğmesine basın. Cihaz hangi ana ekranı kullanacağını sorarsa kendi ana ekranını, sonra **Her zaman**'ı seçin.
4. USB hata ayıklamasını kapatın; Otomatik Engelleyici'yi kapattıysanız yeniden açın.

haze-kiosk'tan geriye hiçbir şey kalmaz. **Sırayı bozmayın:** Kilit açıkken Android uygulamayı silmeyi reddeder ve
`DELETE_FAILED_APP_PINNED` yazar.

### Bilgisayar artık yoksa

Başka herhangi bir bilgisayar olur. Orada 3. ve 4. adımları yapın: USB hata ayıklaması sorusu cihaz kilitliyken de açılır.
Sonra yukarıdaki komutları kullanın.

### USB hata ayıklaması kapalıysa ya da kablo çalışmıyorsa

Yalnızca sıfırlamak kalır ve cihazdaki her şey silinir:

1. Düğmelerin arasında Ayarlar varsa 1. adımdaki gibi oradan sıfırlayın.
2. Yoksa **güvenli modu** başlatın: güç düğmesini basılı tutun, sonra ekrandaki "Kapat"a güvenli mod önerilene kadar basılı
   tutun. Sonradan yüklenen uygulamalar orada çalışmaz; Ayarlar açılmalı ve cihaz sıfırlanabilmelidir. Bu yolu
   denemedik.
3. İkisi de olmazsa internette cihazınızın modelini ve "kurtarma modu" sözünü arayın.

## Bir adım olmazsa

| Gördüğünüz | Yapılacak |
|---|---|
| `adb` tanınmıyor ya da bulunamıyor | Terminal yanlış klasörde ya da `adb`'nin başında `.\` veya `./` eksik |
| `adb devices` boş | Başka kablo ve giriş deneyin. Windows'ta üreticinin [USB sürücüsü](https://developer.android.com/studio/run/oem-usb) eksik olabilir |
| `unauthorized` | Ekranı açıp soruyu cevaplayın. Soru gelmezse kabloyu çıkarıp yeniden takın |
| `already some accounts on the device` | Ayarlar'dan bütün hesapları kaldırın. Yine çıkarsa yeniden sıfırlayıp hiç hesap eklemeyin |
| `already several users` | Diğer kullanıcıları, konuğu ve iş profilini kaldırın |
| 6. adımda `Success` dışında bir cevap | Uygulama yüklü değil ya da komuttaki adı yanlış |
| Silerken `DELETE_FAILED_DEVICE_POLICY_MANAGER` | Android kilidi hâlâ bırakıyor. Birkaç saniye bekleyip komutu yineleyin |
| `on=true locked=false` | Ana ekran düğmesine bir kez basın |
| `not the device owner` | 6. adım yapılmamış |
| Yeni örnek uygulama yüklenmiyor | Önce eskisini [tamamen kaldırın](#tamamen-kaldırmak-ve-silmek) |
| Xiaomi bir komutu reddediyor | Geliştirici seçeneklerinde "USB ile yükle" ve "USB hata ayıklama (Güvenlik ayarları)" seçeneklerini de açın |

## Kendi uygulamanızla

Kütüphaneyi [README'deki](README.tr.md#kendi-uygulamanızda) gibi ekleyin, sonra aynı adımları izleyin. 5. adımda kendi
uygulamanızın dosyasını kullanın, bütün komutlarda `io.github.yarimbyte.kiosk.sample` yerine onun adını yazın.
