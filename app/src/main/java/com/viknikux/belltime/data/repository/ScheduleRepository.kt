package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.ScheduleDao
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import kotlinx.coroutines.flow.Flow

class ScheduleRepository(private val scheduleDao: ScheduleDao) {
    val allScheduleItems: Flow<List<ScheduleItem>> = scheduleDao.getAllScheduleItems()
    val allScheduleItemsWithSubject: Flow<List<ScheduleItemWithSubject>> = scheduleDao.getAllScheduleItemsWithSubject()

    fun getScheduleForDay(dayOfWeek: Int): Flow<List<ScheduleItem>> = scheduleDao.getScheduleForDay(dayOfWeek)

    fun getScheduleForDayWithSubject(dayOfWeek: Int): Flow<List<ScheduleItemWithSubject>> =
        scheduleDao.getScheduleForDayWithSubject(dayOfWeek)

    fun getScheduleForDayAndShiftWithSubject(dayOfWeek: Int, shiftType: Int): Flow<List<ScheduleItemWithSubject>> =
        scheduleDao.getScheduleForDayAndShiftWithSubject(dayOfWeek, shiftType)

    suspend fun getScheduleItemById(id: Long): ScheduleItem? = scheduleDao.getScheduleItemById(id)

    suspend fun insertScheduleItem(item: ScheduleItem): Long {
        val id = scheduleDao.insertScheduleItem(item)
        val insertedItem = scheduleDao.getScheduleItemById(id)
        if (insertedItem != null) placeScheduleItemAtPeriod(insertedItem)
        return id
    }

    suspend fun insertScheduleItems(items: List<ScheduleItem>): List<Long> {
        val ids = scheduleDao.insertScheduleItems(items)
        items.map { it.dayOfWeek }.distinct().forEach { day ->
            compactSchedulePeriodsForDay(day)
        }
        return ids
    }

    suspend fun updateScheduleItem(item: ScheduleItem) {
        val previous = scheduleDao.getScheduleItemById(item.id)
        scheduleDao.updateScheduleItem(item)
        if (previous != null && (previous.dayOfWeek != item.dayOfWeek || previous.shiftType != item.shiftType)) {
            compactSchedulePeriodsForDay(previous.dayOfWeek)
        }
        placeScheduleItemAtPeriod(item)
    }

    suspend fun deleteScheduleItem(item: ScheduleItem) {
        scheduleDao.deleteScheduleItem(item)
        compactSchedulePeriodsForDay(item.dayOfWeek)
    }

    suspend fun deleteScheduleItemById(id: Long) {
        val item = scheduleDao.getScheduleItemById(id)
        scheduleDao.deleteScheduleItemById(id)
        item?.let { compactSchedulePeriodsForDay(it.dayOfWeek) }
    }

    suspend fun clearAllScheduleItems() = scheduleDao.clearAllScheduleItems()

    /** Swaps class content while each destination period keeps its own slot and timeframe. */
    suspend fun swapScheduleItems(item1: ScheduleItem, item2: ScheduleItem) {
        scheduleDao.updateScheduleItems(
            listOf(
                item1.copy(subjectId = item2.subjectId, classroom = item2.classroom),
                item2.copy(subjectId = item1.subjectId, classroom = item1.classroom)
            )
        )
    }

    /** Reorders class content across the existing slot rows without changing their period numbers. */
    suspend fun reorderScheduleItems(itemsInNewOrder: List<ScheduleItem>) {
        itemsInNewOrder
            .groupBy { it.dayOfWeek to it.shiftType }
            .values
            .forEach { group ->
                val slots = group.sortedWith(compareBy({ it.periodIndex }, { it.id }))
                scheduleDao.updateScheduleItems(
                    slots.zip(group).map { (slot, classContent) ->
                        slot.copy(
                            subjectId = classContent.subjectId,
                            classroom = classContent.classroom
                        )
                    }
                )
        }
    }

    suspend fun compactSchedulePeriodsForDay(dayOfWeek: Int) {
        val items = scheduleDao.getScheduleForDayWithSubjectSync(dayOfWeek)
        if (items.isEmpty()) return

        val groupedByShift = items.groupBy { it.scheduleItem.shiftType }
        groupedByShift.forEach { (_, shiftItems) ->
            val ordered = shiftItems
                .sortedWith(compareBy({ it.scheduleItem.periodIndex }, { it.scheduleItem.id }))
                .map { it.scheduleItem }
            if (ordered.indices.any { ordered[it].periodIndex != it + 1 }) {
                scheduleDao.updateScheduleItems(
                    ordered.mapIndexed { index, item -> item.copy(periodIndex = index + 1) }
                )
            }
        }
    }

    private suspend fun placeScheduleItemAtPeriod(item: ScheduleItem) {
        val ordered = scheduleDao.getScheduleForDayWithSubjectSync(item.dayOfWeek)
            .map { it.scheduleItem }
            .filter { it.shiftType == item.shiftType }
            .sortedWith(compareBy({ it.periodIndex }, { it.id }))
            .toMutableList()
        val currentIndex = ordered.indexOfFirst { it.id == item.id }
        if (currentIndex < 0) return

        val movedItem = ordered.removeAt(currentIndex)
        val targetIndex = (item.periodIndex - 1).coerceIn(0, ordered.size)
        ordered.add(targetIndex, movedItem)
        scheduleDao.updateScheduleItems(
            ordered.mapIndexed { index, scheduleItem -> scheduleItem.copy(periodIndex = index + 1) }
        )
    }
}
