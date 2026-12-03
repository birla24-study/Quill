-keepattributes SourceFile,LineNumberTable

-keepattributes Signature

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-dontwarn javax.lang.model.SourceVersion
-dontwarn javax.lang.model.element.Element
-dontwarn javax.lang.model.element.ElementKind
-dontwarn javax.lang.model.type.TypeMirror
-dontwarn javax.lang.model.type.TypeVisitor
-dontwarn javax.lang.model.util.SimpleTypeVisitor8

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers @androidx.room.Entity class * { *; }

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.yugentech.quill.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.yugentech.quill.** {
    *** Companion;
}
-keepclasseswithmembers @kotlinx.serialization.Serializable class com.yugentech.quill.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-dontwarn io.ktor.**

-dontwarn coil.**

-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

-assumenosideeffects class timber.log.Timber {
    public static void v(...);
    public static void d(...);
    public static void i(...);
}

-dontwarn org.jetbrains.annotations.**