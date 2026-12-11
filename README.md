# Dayı Updater

Tek bir uygulamadan **Dayı Radyo** ve **Dayı Player** indirme / güncelleme aracı.

## Özellikler

- GitHub Releases API ile en güncel sürümü çeker
- Cihazda kurulu sürümü okur ve karşılaştırır
- Eski sürüm varsa **Güncelle**, yoksa **İndir & Kur**
- **İkisini de güncelle** butonu — sırayla indirip kurulum ekranını açar
- **Arka planda otomatik kontrol** (günde 1) — güncelleme varsa bildirim gösterir
- İndirme sırasında yüzde progress bar
- FileProvider ile güvenli APK kurulumu
- Android 8+ “Bilinmeyen uygulamalardan yükle” izni
- Android 13+ bildirim izni

## Kaynaklar

| Uygulama     | Repo                | Package         | Güncel  |
|--------------|---------------------|-----------------|---------|
| Dayı Radyo   | ozdek/radyo-turk    | tr.radyo.player | 1.2.2   |
| Dayı Player  | ozdek/dayi-player   | app.dayiplayer  | 0.8.16  |

## Derleme

Android Studio ile aç → Sync → Run

veya:

```bash
cd DayiUpdater
./gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Package

`tr.dayi.updater`

## Not

Dayı Player F-Droid ve TVphile (Play) varyantları atlanır; normal `Dayi-Player.apk` indirilir.


## CI / CD (GitHub Actions)

| Workflow | Tetikleyici | Çıktı |
|----------|-------------|--------|
| **CI** | `main` push / PR | Debug APK artifact |
| **Release** | `v*` tag (ör. `v1.0.0`) | GitHub Release + APK |

### Release yayınlama

```bash
git tag v1.0.0
git push origin v1.0.0
```

Actions → Release workflow → APK `DayiUpdater-1.0.0.apk` ve `DayiUpdater.apk` release sayfasında olur.
