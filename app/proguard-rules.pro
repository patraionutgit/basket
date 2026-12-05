# kotlinx.serialization: keep the generated serializers of our @Serializable classes (the shopping list JSON file).
-keepclassmembers @kotlinx.serialization.Serializable class app.basket.shopping.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.basket.shopping.**$$serializer { *; }
