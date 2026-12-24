# Örnekten kendinizinkine

[🇬🇧 English](your-own.md) · [README'ye dön](README.tr.md)

Örnek uygulama başlangıçtır. Biz onu buraya kadar getirdik: Kendi asistanımız Haze, aynı kütüphaneyle, aynı tablette.

![Haze'in ana ekranı: halkaların içinde hologram, saat ve düğmeler](images/haze.webp)

![Haze bir soru üzerinde çalışıyor, adımları solda görünüyor](images/haze-answer.webp)

Kilitliyken Haze, saatin ve tarihin üstünde yanıp sönen bir ışık küresidir. Dokununca küre açılır, Haze'e dönüşür:

![Kilitli tablet: ışık küresi, saat ve tarih](images/haze-locked.webp)

Haze'in yüzü, sesi ve asistanı bu depoda yok; kilit, konuşan hologram ve örneğin tasarımı var. Bu bölüm biraz Android programlama ister.

## Yolda ne değişti

| Örnekte | Haze'de |
|---|---|
| Kodla çizilen yüz | Aynı halkaların içinde kendi videomuzdan yapılan hologram |
| Düğme saati söylüyor | Düğme dinliyor, soru asistanımıza gidiyor |
| Kutuda iki sabit adım var | Kutuda asistanın düşündükleri ve kullandığı araçlar o anda görünüyor |
| Tarayıcı, kamera, ayarlar, uygulamalar | Kendi panelimiz, tarayıcı, yazmak için klavye, uygulamalar |
| Android'in kendi kilit ekranı | Işık küresi, saat ve tarih |
| Bildirim yok | Sağdaki zil bildirimleri bir çekmecede açıyor |

## Adım adım

### 1. Kendinize alın

[sample](../sample) klasörünü kopyalayın ve `build.gradle` içinde kendi `applicationId` adınızı verin. [Rehberdeki](setup.tr.md)
komutlarda `io.github.yarimbyte.kiosk.sample` yerine artık bu adı yazarsınız.

### 2. Uygulamaları seçin

`res/values/kiosk.xml` içinde:

```xml
<string-array name="kiosk_allowed" translatable="false">
    <item>com.android.settings</item>
    <item>com.example.music</item>
</string-array>
```

Düğmeler `res/layout/home.xml` dosyasında, neyi açtıkları `HomeActivity.onCreate` içindedir.

### 3. Yüzü değiştirin

Çizgi yüz kalabilir. İsterseniz [kendi videonuzdan bir hologram](hologram.tr.md#kendi-videonuzdan-yapın) yapın, klasörünü
assets'e koyun ve `HomeActivity` içinde `face.setHologram("hologram")` çağırın. Dudaklar sesin
kendisini ister: `say()` içinde cümleyi `speak` yerine `synthesizeToFile` ile yazıp [`VoicePlayer` ile çalın](hologram.tr.md#konuşturun).
Kullanma hakkınız olan bir yüz seçin.

### 4. Asistanınızı bağlayın

Yeri `HomeActivity` içindeki `think()`. Soruyu orada kendi sunucunuza ya da modelinize gönderin, cevabı `say()`'e verin:

```java
private void think(String question) {
    face.setState(FaceView.State.THINKING);
    assistant.ask(question, answer -> say(answer));   // kendi kodunuz
}
```

Soruyu ayrı bir iş parçacığında (thread) sorun, cevabı ana iş parçacığında verin. Ücretli bir servisin anahtarını uygulamaya
değil sunucunuza koyun: uygulamayı eline alan herkes onu okuyabilir.

### 5. Dinlemesini sağlayın

Android'in `SpeechRecognizer`'ı konuşmayı yazıya çevirir. Manifest'e `RECORD_AUDIO` iznini ekleyin ve bir kez isteyin.
Halkalar ve çizgi sesinizi izler:

```java
speech.setRecognitionListener(new RecognitionListener() {
    @Override public void onReadyForSpeech(Bundle b) { face.setState(FaceView.State.LISTENING); }
    @Override public void onRmsChanged(float db) { face.setLevel(db / 10); }
    @Override public void onResults(Bundle b) {
        think(b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).get(0));
    }
    // ... diğer metotlar boş kalabilir; onError yüzü IDLE yapar
});
```

### 6. Adımlarını gösterin

Soldaki kutu `steps` adlı yazı alanıdır. Asistanınız bir işe başladıkça ona bir satır ekleyin. Yazı uzarsa onu bir
`ScrollView` içine alın.

### 7. Kendi kilit ekranınız

Android'in kilit ekranının yerine kendi ekranınızı iki adımda koyarsınız. Önce `res/values/kiosk.xml` içinde:

```xml
<bool name="kiosk_lock_screen">false</bool>
```

Sonra `HomeActivity` içinde, ekran kararınca düğmeleri gizleyip dinlenirken ne görünecekse onu gösterin, örneğin bir saat.
İlk dokunuş düğmeleri geri getirir:

```java
@Override protected void onStop() {
    super.onStop();
    if (!getSystemService(PowerManager.class).isInteractive()) showResting(true);   // kendi kodunuz
}
```

Bu bir görünümdür, koruma değildir: herkes dokunup açabilir. PIN'li cihazda Android'in kilit ekranı kalır.

### 8. Kilitleyin

Uygulamayı derleyip [rehberi](setup.tr.md) 5. adımdan izleyin. Cihazda örnek uygulama duruyorsa önce onu
[tamamen kaldırın](setup.tr.md#tamamen-kaldırmak-ve-silmek); kilidi yalnızca bir uygulama tutabilir. Sonra yeni bir sürüm denemek için `adb install -r` ile eskisinin
üzerine yükleyin; kilit kalır.
