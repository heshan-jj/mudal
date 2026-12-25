package com.mudal.shared.data.repository

import com.mudal.shared.data.local.dao.SharedExchangeRateDao
import com.mudal.shared.data.local.entity.SharedExchangeRateEntity
import kotlinx.coroutines.flow.Flow

class RoomSharedExchangeRateRepository(
    private val dao: SharedExchangeRateDao
) : SharedExchangeRateRepository {
    override fun observeAll(): Flow<List<SharedExchangeRateEntity>> = dao.observeAll()
    override suspend fun getRate(fromCurrency: String, toCurrency: String): SharedExchangeRateEntity? =
        dao.getRate(fromCurrency, toCurrency)

    override suspend fun upsert(rate: SharedExchangeRateEntity): Long = dao.upsert(rate)
}
