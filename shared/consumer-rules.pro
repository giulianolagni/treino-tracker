# Aplicadas pelo R8 aos apps que consomem o :shared (backup e protocolo da Data Layer).
-keepattributes *Annotation*, InnerClasses

# Modelos @Serializable, seus serializers gerados e companions.
-keep @kotlinx.serialization.Serializable class com.giuliano.treinotracker.shared.** { *; }
-keep class com.giuliano.treinotracker.shared.**$$serializer { *; }
-keep class com.giuliano.treinotracker.shared.**$Companion { *; }
