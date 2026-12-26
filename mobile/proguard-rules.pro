# Mantém nomes de arquivo e linha para ler stack traces de release.
-keepattributes SourceFile,LineNumberTable

# Room: o TreinoDatabase_Impl é instanciado por reflexão, pelo construtor sem argumentos.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Serviço que o Google Play Services inicia para entregar mensagens do relógio.
-keep class * extends com.google.android.gms.wearable.WearableListenerService { <init>(); }

# A capability em res/values/wear.xml é preservada do shrink de recursos por res/raw/keep.xml.
