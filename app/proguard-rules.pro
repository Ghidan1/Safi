# Keep Android components instantiated by reflection / system
-keep class com.ahmed.safi.work.** { *; }
-keep class com.ahmed.safi.widget.** { *; }
-keep class com.ahmed.safi.ui.SafiViewModel { *; }
-keep class com.ahmed.safi.data.** { *; }
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}
