BUILD THE APK WITHOUT ANDROID STUDIO
1. Make a free account at github.com, then create a new repository (any name, Public or Private).
2. Upload everything from this folder (keep the folder structure). If the hidden ".github" folder
   won't upload, use "Add file > Create new file", type the name  .github/workflows/build.yml
   and paste the contents of that file.
3. Open the repo's "Actions" tab. The "Build APK" run starts by itself (about 5-8 minutes).
   If there is no run, click "Build APK" > "Run workflow".
4. When it shows a green check, open the run and download "Stab60-apk" at the bottom (a zip).
5. Unzip, copy app-debug.apk to your phone, tap it, and allow "Install unknown apps" if asked.
If the run fails (red X), open it and send me the red error text.
