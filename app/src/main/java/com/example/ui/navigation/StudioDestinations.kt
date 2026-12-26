package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface StudioRoute {
    @Serializable
    data object Dashboard : StudioRoute

    @Serializable
    data object UploadPdf : StudioRoute

    @Serializable
    data class Editor(val projectId: Long? = null) : StudioRoute

    @Serializable
    data object AssetLibrary : StudioRoute

    @Serializable
    data object MyProjects : StudioRoute

    @Serializable
    data object Settings : StudioRoute
}
