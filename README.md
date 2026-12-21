# Killa Browser

Browser Android de test, bazat pe GeckoView (motorul Mozilla).

## Compilare pe GitHub (fără PC)
1. Creează un repository nou pe GitHub și încarcă toate fișierele din acest folder.
2. Mergi la tab-ul **Actions**, alegi **Build Killa Browser APK** și apeși **Run workflow**.
3. Când se termină, deschide rularea și descarcă artifact-ul `killa-browser-apk`.
4. Instalează APK-ul pe telefon (permite instalarea din surse necunoscute).

## Versiunea GeckoView
Setată în `gradle.properties`. Dacă build-ul eșuează la dependență, verifică ultima versiune pe
https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-release/ și înlocuiește-o.
