# Fog Vision — Clean Offline Android APK Builder

Yeh project GitHub Actions build ke waqt directly `https://github.com/nsisodiya/fog-vision` se **exact `index.html`** fetch karke APK mein bundle karta hai — aur open hote hi **Instagram/author branding ko hata kar** aik clean, attractive **Start Fog Vision** screen dikhata hai!

## Kya Change Kiya Gaya Hai
- **Clean Start Screen**: Sirf glowing Fog Vision icon, title, short tagline, aur **Start Fog Vision** button.
- **No Instagram / Author Branding**: Social links (`instagram`, `github`, `twitter`, `x.com`, etc.) aur author/credit cards CSS/JS ke zariye auto-hide kar diye gaye hain, aur external links blocked hain.
- **Direct Camera Launch**: **Start Fog Vision** dabate hi camera permission maang kar real Fog Vision camera automatically start ho jata hai.
- **100% Offline**: Zero `INTERNET` permission + `blockNetworkLoads = true` + `WebViewAssetLoader`.

## APK Kaise Banayein (2 Minutes)
1. Is ZIP ko extract karein.
2. Apni new GitHub repository mein saari files (including `.github/workflows/build-apk.yml`) upload/push karein.
3. **Actions** tab mein `Build Exact Fog Vision Offline APK` run hone dein.
4. Build finish hone par **Artifacts** se **`FogVision-Exact-Offline-APK`** (`app-debug.apk`) download karke Android phone par install kar lein!
