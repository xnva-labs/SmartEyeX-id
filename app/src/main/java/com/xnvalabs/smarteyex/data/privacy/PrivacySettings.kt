package com.xnvalabs.smarteyex.data.privacy

/** Snapshot of every privacy toggle a user controls. All data/cloud permissions default OFF. */
data class PrivacySettings(
    val cameraEnabled: Boolean = false,
    val microphoneEnabled: Boolean = false,
    val memoryEnabled: Boolean = false,
    val cloudProcessingEnabled: Boolean = false,
    val faceRecognitionEnabled: Boolean = false,
    val memorySyncEnabled: Boolean = false,
) {
    companion object {
        val DEFAULT = PrivacySettings()
    }
}
