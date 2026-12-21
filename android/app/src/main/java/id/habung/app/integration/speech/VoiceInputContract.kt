package id.habung.app.integration.speech

/**
 * Voice input contract placeholder (M15, TDD §6.13).
 *
 * TODO: wrap Android SpeechRecognizer, show editable transcript before sending
 * to the chat/draft flow, and fall back to manual entry when unavailable.
 */
interface VoiceInputContract {
    suspend fun transcribe(): String?
}
