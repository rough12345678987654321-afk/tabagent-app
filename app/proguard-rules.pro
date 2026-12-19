# R8 Full Mode rules for TabAgent v2
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Android entry points
-keep public class com.tabagent.app.ui.MainActivity
-keep public class com.tabagent.app.ui.CrashHandlerActivity
-keep public class com.tabagent.app.a11y.TabAgentAccessibilityService
-keep public class com.tabagent.app.ui.SetupOverlayService
