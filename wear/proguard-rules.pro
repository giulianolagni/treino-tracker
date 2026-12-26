# Mantém nomes de arquivo e linha para ler stack traces de release.
-keepattributes SourceFile,LineNumberTable

# Serviço que o Google Play Services inicia para entregar o estado publicado pelo celular.
-keep class * extends com.google.android.gms.wearable.WearableListenerService { <init>(); }

# A capability em res/values/wear.xml é preservada do shrink de recursos por res/raw/keep.xml.
