# Engine Java shell is called from native code by name.
-keep class org.ppsspp.ppsspp.** { *; }
-keep class uk.jj.psppro.engine.** { *; }
-keep class uk.jj.psppro.emu.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-dontwarn org.ppsspp.**
