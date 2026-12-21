package id.habung.app.data.remote

import id.habung.app.data.remote.dto.HealthResponse
import retrofit2.Response
import retrofit2.http.GET

/**
 * Retrofit API interface placeholder.
 * TODO: add endpoints per TDD §7.2 (auth, accounts, transactions, budgets, chat, ...).
 */
interface HabungApiService {
    @GET("health")
    suspend fun health(): Response<HealthResponse>
}
