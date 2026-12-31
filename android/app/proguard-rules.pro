-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.cinevault.tv.model.** { *; }
-keep,includedescriptorclasses class com.cinevault.tv.network.** { *; }
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$$serializer { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-keepclassmembers class com.pierfrancescosoffritti.** { *; }

# Media3 FFmpeg audio decoder extension (reflection from DefaultRenderersFactory & JNI from libffmpegJNI.so)
-keep class androidx.media3.decoder.ffmpeg.FfmpegLibrary { *; }
-keep,includedescriptorclasses class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer {
    <init>(...);
    *;
}
-keep,includedescriptorclasses class androidx.media3.decoder.ffmpeg.FfmpegAudioDecoder {
    native <methods>;
    java.nio.ByteBuffer growOutputBuffer(androidx.media3.decoder.SimpleDecoderOutputBuffer, int);
    *;
}
-keep class androidx.media3.decoder.ffmpeg.FfmpegDecoderException { *; }
-keep class androidx.media3.decoder.SimpleDecoderOutputBuffer { *; }
-dontwarn androidx.media3.decoder.ffmpeg.**

# libass ASS/SSA subtitle renderer (reflective lookup for AssHandler, AssSubtitleView & MatroskaExtractor internals)
-keep class io.github.peerless2012.ass.** { *; }
-keep class io.github.peerless2012.ass.media.extractor.AssMatroskaExtractor { *; }
-keepclassmembers class androidx.media3.extractor.mkv.MatroskaExtractor {
    androidx.media3.extractor.ExtractorOutput extractorOutput;
    androidx.media3.common.util.ParsableByteArray subtitleSample;
}
-dontwarn io.github.peerless2012.ass.**

# Strip verbose/debug logs from release builds for lower runtime overhead and smaller DEX.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
