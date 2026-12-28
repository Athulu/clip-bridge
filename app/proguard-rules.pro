# Kod jest otwarty, a czytelne nazwy w logach błędów są więcej warte niż kilkaset kB.
-dontobfuscate

# Silnik uruchamia programy i rozpakowuje archiwa z pomocą klas szukanych po nazwie.
-keep class com.yausername.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }

# Opcjonalne formaty archiwów, których aplikacja nie używa.
-dontwarn org.apache.commons.compress.**
-dontwarn com.fasterxml.jackson.**
