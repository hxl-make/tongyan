package com.tongyan.app

import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val fixtureJson = Json { encodeDefaults = true }

internal fun sampleDormState(dormName: String = "6栋402"): DormState {
    val m1 = Roommate(id = "m-1", name = "小禾", statusId = "in_dorm", merit = 40, shields = 1)
    val m2 = Roommate(id = "m-2", name = "阿远", statusId = "canteen", merit = 25, shields = 0)
    val m3 = Roommate(id = "m-3", name = "陈晨", statusId = "library", merit = 20, shields = 0)
    val m4 = Roommate(id = "m-4", name = "小满", statusId = "headphones", merit = 20, shields = 0)
    val members = listOf(m1, m2, m3, m4)
    return DormState(
        onboarded = true,
        dormName = dormName,
        activeMemberId = m1.id,
        members = members,
        chores = ChoreState(rotation = members.map { it.id }),
        quietRule = QuietRule(start = "23:30", end = "07:00", confirmedIds = listOf(m1.id, m2.id)),
        sharedItems = listOf(
            SharedItem(name = "大功率吹风机", note = "靠门桌角", ownerId = m1.id, ownerName = m1.name),
            SharedItem(name = "十字螺丝刀/工具盒", note = "阳台柜子", ownerId = m2.id, ownerName = m2.name),
        ),
    )
}

internal fun seededRepo(file: File, dormName: String = "6栋402"): DormRepository {
    file.writeText(fixtureJson.encodeToString(sampleDormState(dormName)))
    return DormRepository(file)
}
