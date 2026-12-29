# MyCut

MyCut ek halka, free video editor hai — CapCut-style timeline, filters,
effects, stickers, music, colour grading aur MP4/WebM export ke saath.

## Structure
- `index.html` — poora editor ek hi file me (browser me seedha chalta hai)
- `android/` — Android app ka source (WebView wrapper, gallery se video
  uthana, export gallery me save karna, mic permission)
- Filters/effects/stickers/music app me nahi hain — wo online server
  (GitHub repo `mycut-lut-library-`) se click par download hote hain aur
  phone me save hokar offline bhi chalte hain. Isiliye app bahut halka hai.

## Chalana
- Web: `index.html` browser me kholo, ya GitHub Pages on karke online chalao.
- Android: `android/README.md` dekho. App icon PNG aur ready APK is repo me
  nahi hain — icon `android/tools/make_icons.py` se banta hai.
