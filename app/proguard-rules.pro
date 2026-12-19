# Raha VPN ProGuard / R8 rules

# Keep Room entities & DAOs
-keep class com.example.data.local.** { *; }
# Keep Firestore remote models
-keep class com.example.data.remote.** { *; }

# Keep optional native VPN core AAR bindings (sing-box / Xray)
-dontwarn io.nekohasekai.libbox.**
-keep class io.nekohasekai.libbox.** { *; }
-dontwarn libv2ray.**
-keep class libv2ray.** { *; }

# OkHttp / Retrofit
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep VPN service, Tile, Widget, and BootReceiver entrypoints
-keep public class com.example.vpn.RahaVpnService
-keep public class com.example.tile.VpnQuickTileService
-keep public class com.example.widget.VpnAppWidgetProvider
-keep public class com.example.receiver.BootReceiver
