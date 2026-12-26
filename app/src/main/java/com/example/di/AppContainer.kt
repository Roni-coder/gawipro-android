package com.example.di

import android.content.Context
import com.example.ai.AiDocumentStudioService
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.StudioRepository
import com.example.pdf.PdfEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    val studioRepository = StudioRepository(appContext, database.studioDao())
    val settingsRepository = SettingsRepository(appContext)
    val aiDocumentStudioService = AiDocumentStudioService(appContext)

    init {
        PdfEngine.ensureInitialized(appContext)
    }
}
