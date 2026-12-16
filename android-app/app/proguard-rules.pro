# Keep rules are added as features land (Media3, NewPipeExtractor, Room,
# kotlinx.serialization).
#
# Rhino (bundled by NewPipeExtractor for YouTube signature deciphering)
# references java.beans, which does not exist on Android. Those code paths
# are never reached on device, so R8 only needs to be told they are absent.
-dontwarn java.beans.**
