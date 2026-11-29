package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_settings")

enum class ResponseMode {
  QUICK,
  NORMAL,
  DEEP,
}

enum class CommunicationStyle {
  NATURAL,
  CONCISE,
  TECHNICAL,
  WARM,
}

enum class AspectRatioOption(val label: String, val sizeForOpenAi: String) {
  RATIO_1_1("1:1", "1024x1024"),
  RATIO_16_9("16:9", "1792x1024"),
  RATIO_9_16("9:16", "1024x1792"),
  RATIO_4_3("4:3", "1024x1024"),
  RATIO_3_4("3:4", "1024x1024"),
}

enum class ImageQualityOption {
  STANDARD,
  HIGH,
}

data class UserSettings(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val language: AppLanguage = AppLanguage.EN,
  val responseMode: ResponseMode = ResponseMode.QUICK,
  val communicationStyle: CommunicationStyle = CommunicationStyle.NATURAL,
  val smartRoutingEnabled: Boolean = true,
  val defaultTextModelId: String = NovaDatabase.DEFAULT_BALANCED_MODEL_ID,
  val defaultImageModelId: String = NovaDatabase.DEFAULT_IMAGE_MODEL_ID,
  val defaultAspectRatio: AspectRatioOption = AspectRatioOption.RATIO_1_1,
  val defaultImageQuality: ImageQualityOption = ImageQualityOption.STANDARD,
)

class SettingsStore(private val context: Context) {
  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val LANGUAGE = stringPreferencesKey("language")
    val RESPONSE_MODE = stringPreferencesKey("response_mode")
    val COMM_STYLE = stringPreferencesKey("comm_style")
    val SMART_ROUTING = booleanPreferencesKey("smart_routing")
    val DEFAULT_TEXT_MODEL = stringPreferencesKey("default_text_model")
    val DEFAULT_IMAGE_MODEL = stringPreferencesKey("default_image_model")
    val DEFAULT_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
    val DEFAULT_IMAGE_QUALITY = stringPreferencesKey("default_image_quality")
  }

  val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
    UserSettings(
      themeMode = enumValues<ThemeMode>().firstOrNull { it.name == prefs[Keys.THEME_MODE] }
        ?: ThemeMode.DARK,
      language = enumValues<AppLanguage>().firstOrNull { it.name == prefs[Keys.LANGUAGE] }
        ?: AppLanguage.EN,
      responseMode = enumValues<ResponseMode>().firstOrNull { it.name == prefs[Keys.RESPONSE_MODE] }
        ?: ResponseMode.QUICK,
      communicationStyle = enumValues<CommunicationStyle>().firstOrNull {
        it.name == prefs[Keys.COMM_STYLE]
      } ?: CommunicationStyle.NATURAL,
      smartRoutingEnabled = prefs[Keys.SMART_ROUTING] ?: true,
      defaultTextModelId = prefs[Keys.DEFAULT_TEXT_MODEL] ?: NovaDatabase.DEFAULT_BALANCED_MODEL_ID,
      defaultImageModelId = prefs[Keys.DEFAULT_IMAGE_MODEL] ?: NovaDatabase.DEFAULT_IMAGE_MODEL_ID,
      defaultAspectRatio = enumValues<AspectRatioOption>().firstOrNull {
        it.name == prefs[Keys.DEFAULT_ASPECT_RATIO]
      } ?: AspectRatioOption.RATIO_1_1,
      defaultImageQuality = enumValues<ImageQualityOption>().firstOrNull {
        it.name == prefs[Keys.DEFAULT_IMAGE_QUALITY]
      } ?: ImageQualityOption.STANDARD,
    )
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
  }

  suspend fun setResponseMode(mode: ResponseMode) {
    context.dataStore.edit { it[Keys.RESPONSE_MODE] = mode.name }
  }

  suspend fun setCommunicationStyle(style: CommunicationStyle) {
    context.dataStore.edit { it[Keys.COMM_STYLE] = style.name }
  }

  suspend fun setSmartRoutingEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.SMART_ROUTING] = enabled }
  }

  suspend fun setDefaultTextModelId(modelId: String) {
    context.dataStore.edit { it[Keys.DEFAULT_TEXT_MODEL] = modelId }
  }

  suspend fun setDefaultImageModelId(modelId: String) {
    context.dataStore.edit { it[Keys.DEFAULT_IMAGE_MODEL] = modelId }
  }

  suspend fun setDefaultAspectRatio(ratio: AspectRatioOption) {
    context.dataStore.edit { it[Keys.DEFAULT_ASPECT_RATIO] = ratio.name }
  }

  suspend fun setDefaultImageQuality(quality: ImageQualityOption) {
    context.dataStore.edit { it[Keys.DEFAULT_IMAGE_QUALITY] = quality.name }
  }
}
