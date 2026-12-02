# Firestore documents are mapped by hand (Codec), so no model classes are read by reflection.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class **$$serializer { *; }
-keepclassmembers class com.thealgothrim.dueline.** { *** Companion; kotlinx.serialization.KSerializer serializer(...); }

# Glance creates action callbacks by class name.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

# WorkManager creates workers by class name.
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# Credential Manager finds its Play services provider by class name.
-keep class androidx.credentials.playservices.** { *; }
