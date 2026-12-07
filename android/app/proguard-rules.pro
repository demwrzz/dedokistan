-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Cüzdan: web3j kelime listesini sınıfın paketinden okur, paket adı korunmalı
-keep class org.web3j.crypto.** { *; }
-dontwarn org.web3j.**
-dontwarn com.fasterxml.jackson.**
-dontwarn org.slf4j.**
-dontwarn java.beans.**
