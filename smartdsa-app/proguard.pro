# SmartDSA obfuscation rules.
# Goal: rename the proprietary algorithm code (org.smartdsa.**) so the jar inside
# the installer cannot be read back into meaningful source. Third-party libraries are
# kept untouched (they rely on reflection / service loading), so runtime behaviour is
# unchanged. We only rename; we do not shrink or optimise, to avoid removing anything
# a library loads reflectively.

-dontshrink
-dontoptimize
-dontwarn
-ignorewarnings

# Strip source file names and line numbers from our code (decompilers lose their anchors);
# keep the attributes libraries need at runtime.
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Entry point must keep its name so the manifest can find it.
-keep public class org.smartdsa.app.SmartDsaApp {
    public static void main(java.lang.String[]);
}

# Enum constant names are persisted in user Preferences (MaskStrategy.name() / valueOf),
# so their names must survive; methods/fields of our enums otherwise obfuscate.
-keepclassmembers enum org.smartdsa.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    *** *;
}

# Keep every third-party library class, member and resource exactly as-is.
-keep class !org.smartdsa.**,** { *; }
-keepclassmembers class !org.smartdsa.**,** { *; }
