package com.mudal.shared.domain.usecase

import com.mudal.shared.data.local.entity.SharedExchangeRateEntity
import com.mudal.shared.data.repository.SharedExchangeRateRepository
import com.mudal.shared.core.SharedTimeConstants
import com.mudal.shared.data.util.currentTimeMillis

class ManageExchangeRateUseCase(
    private val repository: SharedExchangeRateRepository
) {
    suspend fun upsertRate(
        fromCurrency: String,
        toCurrency: String,
        rateMicros: Long,
        ttlMillis: Long = SharedTimeConstants.MILLIS_PER_DAY
    ) {
        val now = currentTimeMillis()
        repository.upsert(
            SharedExchangeRateEntity(
                fromCurrency = fromCurrency.uppercase(),
                toCurrency = toCurrency.uppercase(),
                rateMicros = rateMicros,
                provider = "manual",
                updatedAtEpochMillis = now,
                expiresAtEpochMillis = now + ttlMillis
            )
        )
    }
}
