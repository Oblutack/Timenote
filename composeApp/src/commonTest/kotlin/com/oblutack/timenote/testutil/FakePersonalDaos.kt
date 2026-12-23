package com.oblutack.timenote.testutil

import com.oblutack.timenote.data.database.DayPageDao
import com.oblutack.timenote.data.database.DayPageEntity
import com.oblutack.timenote.data.database.GoalDao
import com.oblutack.timenote.data.database.GoalEntity
import com.oblutack.timenote.data.database.InboxDao
import com.oblutack.timenote.data.database.InboxItemEntity
import com.oblutack.timenote.data.database.TemplateDao
import com.oblutack.timenote.data.database.TemplateEntity
import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.data.repository.DayPageRepository
import com.oblutack.timenote.data.repository.GoalRepository
import com.oblutack.timenote.data.repository.InboxRepository
import com.oblutack.timenote.data.repository.SavedSearchRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.data.repository.StampedPersonalEdits
import com.oblutack.timenote.data.repository.TemplateRepository
import com.oblutack.timenote.data.repository.WriteLock
import com.oblutack.timenote.sync.PersonalStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeGoalDao : GoalDao {
    val rows = MutableStateFlow<List<GoalEntity>>(emptyList())
    override fun observeGoals() = rows
    override suspend fun upsert(goal: GoalEntity) { rows.value = rows.value.filter { it.id != goal.id } + goal }
    override suspend fun delete(id: String) { rows.value = rows.value.filter { it.id != id } }
}

class FakeTemplateDao : TemplateDao {
    val rows = MutableStateFlow<List<TemplateEntity>>(emptyList())
    override fun observeTemplates() = rows
    override suspend fun upsert(template: TemplateEntity) { rows.value = rows.value.filter { it.id != template.id } + template }
    override suspend fun delete(id: String) { rows.value = rows.value.filter { it.id != id } }
}

class FakeInboxDao : InboxDao {
    val rows = MutableStateFlow<List<InboxItemEntity>>(emptyList())
    override fun observeItems() = rows
    override suspend fun upsert(item: InboxItemEntity) { rows.value = rows.value.filter { it.id != item.id } + item }
    override suspend fun delete(id: String) { rows.value = rows.value.filter { it.id != id } }
}

class FakeDayPageDao : DayPageDao {
    val rows = MutableStateFlow<Map<Int, DayPageEntity>>(emptyMap())
    override fun observe(day: Int) = rows.map { it[day] }
    override suspend fun get(day: Int) = rows.value[day]
    override suspend fun getAll() = rows.value.values.toList()
    override suspend fun upsert(page: DayPageEntity) { rows.value = rows.value + (page.day to page) }
}

/** The extras of one device, wired as in the app: every change is stamped and [store] reads and merges them. */
class PersonalDevice(dao: TimenoteDao, name: String, lock: WriteLock, now: () -> Long) {
    val goalDao = FakeGoalDao()
    val templateDao = FakeTemplateDao()
    val inboxDao = FakeInboxDao()
    val dayDao = FakeDayPageDao()
    val settings = SettingsRepository(FakeDataStore())
    var edits = 0
    private val stamped = StampedPersonalEdits(dao, FakeDeviceId(name), lock, now, onEdited = { edits++ })
    val goals = GoalRepository(goalDao, stamped)
    val templates = TemplateRepository(templateDao, stamped)
    val inbox = InboxRepository(inboxDao, stamped, now)
    val days = DayPageRepository(dayDao, stamped)
    val searches = SavedSearchRepository(settings, stamped)
    val store = PersonalStore(goalDao, templateDao, inboxDao, dayDao, settings, dao, FakeDeviceId(name), lock, now)
}
