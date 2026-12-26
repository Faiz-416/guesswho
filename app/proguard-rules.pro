# Preserve annotations and generic signatures for Firestore model mapping & Kotlin metadata
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# App data models serialized/deserialized via Firebase Firestore reflection
-keep class com.example.model.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}

# Preserve WebRTC native JNI callbacks and audio device modules
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
-keep class io.getstream.webrtc.** { *; }
-dontwarn io.getstream.webrtc.**

# Preserve Coil custom fetchers and networking classes
-keep class com.example.data.CloudDeckImageFetcher** { *; }
-keepnames class okhttp3.** { *; }
-dontwarn javax.naming.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn okio.**
-dontwarn org.slf4j.**

# Preserve Kotlin serialization metadata/serializers if bundled by dependencies
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
