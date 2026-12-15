package com.example.core.engine

import com.example.core.model.FamilyMember
import com.example.core.model.FamilyRelationship
import com.example.core.model.MemberGender
import com.example.core.model.RelationshipType

data class RelationshipResult(
    val isIncomplete: Boolean,
    val arabicTitle: String,
    val englishTitle: String,
    val arabicExplanation: String,
    val englishExplanation: String,
    val pathNames: List<String> = emptyList()
)

object RelationshipEngine {

    /**
     * Calculates the kinship relationship of [targetId] relative to [sourceId]
     * ("How is target related to source?").
     * Never fabricates relationships if the graph lacks connecting edges.
     */
    fun calculate(
        sourceId: String,
        targetId: String,
        members: List<FamilyMember>,
        relationships: List<FamilyRelationship>
    ): RelationshipResult {
        val memberMap = members.associateBy { it.id }
        val source = memberMap[sourceId]
        val target = memberMap[targetId]

        if (source == null || target == null) {
            return incompleteResult()
        }
        if (sourceId == targetId) {
            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = "أنت / نفس الشخص",
                englishTitle = "Self",
                arabicExplanation = "هذا هو نفس الفرد المختار.",
                englishExplanation = "This is the same selected person.",
                pathNames = listOf(source.fullName)
            )
        }

        val parentsOf = mutableMapOf<String, MutableSet<String>>()
        val childrenOf = mutableMapOf<String, MutableSet<String>>()
        val spousesOf = mutableMapOf<String, MutableSet<String>>()
        val explicitSiblingsOf = mutableMapOf<String, MutableSet<String>>()

        for (rel in relationships) {
            if (!memberMap.containsKey(rel.sourceMemberId) || !memberMap.containsKey(rel.targetMemberId)) continue
            when (rel.typeEnum()) {
                RelationshipType.PARENT_CHILD -> {
                    childrenOf.getOrPut(rel.sourceMemberId) { linkedSetOf() }.add(rel.targetMemberId)
                    parentsOf.getOrPut(rel.targetMemberId) { linkedSetOf() }.add(rel.sourceMemberId)
                }
                RelationshipType.SPOUSE -> {
                    spousesOf.getOrPut(rel.sourceMemberId) { linkedSetOf() }.add(rel.targetMemberId)
                    spousesOf.getOrPut(rel.targetMemberId) { linkedSetOf() }.add(rel.sourceMemberId)
                }
                RelationshipType.SIBLING -> {
                    explicitSiblingsOf.getOrPut(rel.sourceMemberId) { linkedSetOf() }.add(rel.targetMemberId)
                    explicitSiblingsOf.getOrPut(rel.targetMemberId) { linkedSetOf() }.add(rel.sourceMemberId)
                }
            }
        }

        // Direct Spouse
        if (targetId in (spousesOf[sourceId] ?: emptySet())) {
            val isMale = target.genderEnum() == MemberGender.MALE
            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = if (isMale) "زوج" else "زوجة",
                englishTitle = if (isMale) "Husband" else "Wife",
                arabicExplanation = if (isMale) "${target.fullName} هو زوج ${source.fullName}." else "${target.fullName} هي زوجة ${source.fullName}.",
                englishExplanation = if (isMale) "${target.fullName} is ${source.fullName}'s husband." else "${target.fullName} is ${source.fullName}'s wife.",
                pathNames = listOf(source.fullName, target.fullName)
            )
        }

        // Direct Siblings (shared parent OR explicit sibling link)
        val sourceParents = parentsOf[sourceId] ?: emptySet()
        val targetParents = parentsOf[targetId] ?: emptySet()
        val sharedParents = sourceParents.intersect(targetParents)
        if (sharedParents.isNotEmpty() || targetId in (explicitSiblingsOf[sourceId] ?: emptySet())) {
            val isMale = target.genderEnum() == MemberGender.MALE
            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = if (isMale) "أخ" else "أخت",
                englishTitle = if (isMale) "Brother" else "Sister",
                arabicExplanation = if (isMale) "${target.fullName} هو أخو ${source.fullName}." else "${target.fullName} هي أخت ${source.fullName}.",
                englishExplanation = if (isMale) "${target.fullName} is ${source.fullName}'s brother." else "${target.fullName} is ${source.fullName}'s sister.",
                pathNames = listOf(source.fullName, target.fullName)
            )
        }

        // Ancestor distances from source and from target
        val sourceAncestors = computeAncestorDepths(sourceId, parentsOf)
        val targetAncestors = computeAncestorDepths(targetId, parentsOf)

        // Direct Ancestor (target is ancestor of source)
        val upDepth = sourceAncestors[targetId]
        if (upDepth != null && upDepth > 0) {
            return buildDirectAncestorResult(source, target, upDepth, parentsOf, memberMap)
        }

        // Direct Descendant (target is descendant of source)
        val downDepth = targetAncestors[sourceId]
        if (downDepth != null && downDepth > 0) {
            return buildDirectDescendantResult(source, target, downDepth)
        }

        // Common Ancestor (LCA) for Uncle/Aunt, Nephew/Niece, Cousins
        val commonAncestors = sourceAncestors.keys.intersect(targetAncestors.keys)
        if (commonAncestors.isNotEmpty()) {
            val bestLca = commonAncestors.minByOrNull { lca ->
                (sourceAncestors[lca] ?: 99) + (targetAncestors[lca] ?: 99)
            }!!
            val dSource = sourceAncestors[bestLca] ?: 0
            val dTarget = targetAncestors[bestLca] ?: 0
            val lcaMember = memberMap[bestLca]
            val side = determineSide(sourceId, bestLca, parentsOf, memberMap)
            return buildCollateralResult(source, target, dSource, dTarget, side, lcaMember)
        }

        // Check Sibling-based collateral (if parents weren't linked, but explicit sibling link connects to parent/child)
        val sourceSiblings = explicitSiblingsOf[sourceId] ?: emptySet()
        for (sib in sourceSiblings) {
            if (targetId in (childrenOf[sib] ?: emptySet())) {
                val isMale = target.genderEnum() == MemberGender.MALE
                return RelationshipResult(
                    isIncomplete = false,
                    arabicTitle = if (isMale) "ابن الأخ / الأخت" else "بنت الأخ / الأخت",
                    englishTitle = if (isMale) "Nephew" else "Niece",
                    arabicExplanation = "${target.fullName} هو ${if (isMale) "ابن" else "بنت"} ${memberMap[sib]?.fullName ?: "شقيق"}.",
                    englishExplanation = "${target.fullName} is ${source.fullName}'s ${if (isMale) "nephew" else "niece"}.",
                    pathNames = listOf(source.fullName, memberMap[sib]?.fullName ?: "", target.fullName).filter { it.isNotBlank() }
                )
            }
        }

        // General shortest undirected path (e.g., in-law connection)
        val bfsPath = shortestUndirectedPath(sourceId, targetId, parentsOf, childrenOf, spousesOf, explicitSiblingsOf)
        if (bfsPath != null && bfsPath.size >= 2) {
            val names = bfsPath.mapNotNull { memberMap[it]?.fullName }
            // Check 2-hop in-law cases (spouse's parent/sibling/child)
            if (bfsPath.size == 3) {
                val mid = bfsPath[1]
                if (mid in (spousesOf[sourceId] ?: emptySet())) {
                    if (targetId in (parentsOf[mid] ?: emptySet())) {
                        val isMale = target.genderEnum() == MemberGender.MALE
                        return RelationshipResult(
                            isIncomplete = false,
                            arabicTitle = if (isMale) "حمو (أبو الزوج/الزوجة)" else "حماة (أم الزوج/الزوجة)",
                            englishTitle = if (isMale) "Father-in-law" else "Mother-in-law",
                            arabicExplanation = "${target.fullName} هو والد زوج/زوجة ${source.fullName}.",
                            englishExplanation = "${target.fullName} is ${source.fullName}'s ${if (isMale) "father-in-law" else "mother-in-law"}.",
                            pathNames = names
                        )
                    }
                    val midParents = parentsOf[mid] ?: emptySet()
                    if (midParents.intersect(parentsOf[targetId] ?: emptySet()).isNotEmpty() || targetId in (explicitSiblingsOf[mid] ?: emptySet())) {
                        val isMale = target.genderEnum() == MemberGender.MALE
                        return RelationshipResult(
                            isIncomplete = false,
                            arabicTitle = if (isMale) "صهر / نسيب" else "أخت الزوج / الزوجة",
                            englishTitle = if (isMale) "Brother-in-law" else "Sister-in-law",
                            arabicExplanation = "${target.fullName} يرتبط بـ ${source.fullName} عن طريق المصاهرة.",
                            englishExplanation = "${target.fullName} is ${source.fullName}'s ${if (isMale) "brother-in-law" else "sister-in-law"}.",
                            pathNames = names
                        )
                    }
                }
            }

            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = "قرابة عائلية (${bfsPath.size - 1} درجات)",
                englishTitle = "Extended Relative (${bfsPath.size - 1} steps)",
                arabicExplanation = "يرتبط ${target.fullName} بـ ${source.fullName} عبر المسار العائلي الموضح.",
                englishExplanation = "${target.fullName} is connected to ${source.fullName} through ${bfsPath.size - 1} verified family links.",
                pathNames = names
            )
        }

        return incompleteResult()
    }

    private fun incompleteResult(): RelationshipResult = RelationshipResult(
        isIncomplete = true,
        arabicTitle = "معلومات غير مكتملة",
        englishTitle = "Incomplete Information",
        arabicExplanation = "معلومات صلة القرابة غير مكتملة.",
        englishExplanation = "Relationship information is incomplete."
    )

    private fun computeAncestorDepths(startId: String, parentsOf: Map<String, Set<String>>): Map<String, Int> {
        val depths = mutableMapOf<String, Int>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(startId to 0)
        while (queue.isNotEmpty()) {
            val (curr, d) = queue.removeFirst()
            for (parent in parentsOf[curr] ?: emptySet()) {
                val nextD = d + 1
                if (parent !in depths || nextD < depths[parent]!!) {
                    depths[parent] = nextD
                    queue.add(parent to nextD)
                }
            }
        }
        return depths
    }

    private enum class LineageSide { PATERNAL, MATERNAL, UNKNOWN }

    private fun determineSide(
        sourceId: String,
        ancestorId: String,
        parentsOf: Map<String, Set<String>>,
        memberMap: Map<String, FamilyMember>
    ): LineageSide {
        val directParents = parentsOf[sourceId] ?: return LineageSide.UNKNOWN
        for (pId in directParents) {
            if (pId == ancestorId || computeAncestorDepths(pId, parentsOf).containsKey(ancestorId)) {
                return when (memberMap[pId]?.genderEnum()) {
                    MemberGender.MALE -> LineageSide.PATERNAL
                    MemberGender.FEMALE -> LineageSide.MATERNAL
                    null -> LineageSide.UNKNOWN
                }
            }
        }
        return LineageSide.UNKNOWN
    }

    private fun buildDirectAncestorResult(
        source: FamilyMember,
        target: FamilyMember,
        depth: Int,
        parentsOf: Map<String, Set<String>>,
        memberMap: Map<String, FamilyMember>
    ): RelationshipResult {
        val isMale = target.genderEnum() == MemberGender.MALE
        val side = determineSide(source.id, target.id, parentsOf, memberMap)
        return when (depth) {
            1 -> RelationshipResult(
                isIncomplete = false,
                arabicTitle = if (isMale) "الأب" else "الأم",
                englishTitle = if (isMale) "Father" else "Mother",
                arabicExplanation = if (isMale) "${target.fullName} هو والد ${source.fullName}." else "${target.fullName} هي والدة ${source.fullName}.",
                englishExplanation = if (isMale) "This person is ${source.fullName}'s father." else "This person is ${source.fullName}'s mother.",
                pathNames = listOf(source.fullName, target.fullName)
            )
            2 -> {
                val sideAr = when (side) {
                    LineageSide.PATERNAL -> "من جهة الأب"
                    LineageSide.MATERNAL -> "من جهة الأم"
                    LineageSide.UNKNOWN -> ""
                }
                val sideEn = when (side) {
                    LineageSide.PATERNAL -> "Paternal "
                    LineageSide.MATERNAL -> "Maternal "
                    LineageSide.UNKNOWN -> ""
                }
                val baseAr = if (isMale) "الجد" else "الجدة"
                val baseEn = if (isMale) "Grandfather" else "Grandmother"
                RelationshipResult(
                    isIncomplete = false,
                    arabicTitle = "$baseAr $sideAr".trim(),
                    englishTitle = "$sideEn$baseEn",
                    arabicExplanation = "${target.fullName} هو $baseAr $sideAr لـ ${source.fullName}.".replace("  ", " "),
                    englishExplanation = "${target.fullName} is ${source.fullName}'s ${sideEn.lowercase()}${baseEn.lowercase()}.",
                    pathNames = listOf(source.fullName, target.fullName)
                )
            }
            else -> {
                val baseAr = if (isMale) "جد أكبر (الجيل -$depth)" else "جدة كبرى (الجيل -$depth)"
                val greats = "Great-".repeat(depth - 2)
                val baseEn = "$greats${if (isMale) "Grandfather" else "Grandmother"}"
                RelationshipResult(
                    isIncomplete = false,
                    arabicTitle = baseAr,
                    englishTitle = baseEn,
                    arabicExplanation = "${target.fullName} هو من الأجداد المباشرين لـ ${source.fullName} ($depth أجيال).",
                    englishExplanation = "${target.fullName} is ${source.fullName}'s $baseEn.",
                    pathNames = listOf(source.fullName, target.fullName)
                )
            }
        }
    }

    private fun buildDirectDescendantResult(
        source: FamilyMember,
        target: FamilyMember,
        depth: Int
    ): RelationshipResult {
        val isMale = target.genderEnum() == MemberGender.MALE
        return when (depth) {
            1 -> RelationshipResult(
                isIncomplete = false,
                arabicTitle = if (isMale) "الابن" else "الابنة",
                englishTitle = if (isMale) "Son" else "Daughter",
                arabicExplanation = if (isMale) "${target.fullName} هو ابن ${source.fullName}." else "${target.fullName} هي ابنة ${source.fullName}.",
                englishExplanation = if (isMale) "${target.fullName} is ${source.fullName}'s son." else "${target.fullName} is ${source.fullName}'s daughter.",
                pathNames = listOf(source.fullName, target.fullName)
            )
            2 -> RelationshipResult(
                isIncomplete = false,
                arabicTitle = if (isMale) "الحفيد" else "الحفيدة",
                englishTitle = if (isMale) "Grandson" else "Granddaughter",
                arabicExplanation = if (isMale) "${target.fullName} هو حفيد ${source.fullName}." else "${target.fullName} هي حفيدة ${source.fullName}.",
                englishExplanation = if (isMale) "${target.fullName} is ${source.fullName}'s grandson." else "${target.fullName} is ${source.fullName}'s granddaughter.",
                pathNames = listOf(source.fullName, target.fullName)
            )
            else -> {
                val baseEn = "Great-".repeat(depth - 2) + if (isMale) "Grandson" else "Granddaughter"
                RelationshipResult(
                    isIncomplete = false,
                    arabicTitle = if (isMale) "ابن الحفيد ($depth أجيال)" else "بنت الحفيد ($depth أجيال)",
                    englishTitle = baseEn,
                    arabicExplanation = "${target.fullName} من أحفاد ${source.fullName} المباشرين.",
                    englishExplanation = "${target.fullName} is ${source.fullName}'s $baseEn.",
                    pathNames = listOf(source.fullName, target.fullName)
                )
            }
        }
    }

    private fun buildCollateralResult(
        source: FamilyMember,
        target: FamilyMember,
        dSource: Int,
        dTarget: Int,
        side: LineageSide,
        lcaMember: FamilyMember?
    ): RelationshipResult {
        val isMale = target.genderEnum() == MemberGender.MALE
        val lcaName = lcaMember?.fullName ?: ""

        // Uncle / Aunt (dSource == 2, dTarget == 1)
        if (dSource == 2 && dTarget == 1) {
            val (ar, en) = when (side) {
                LineageSide.PATERNAL -> if (isMale) "العم" to "Paternal Uncle" else "العمة" to "Paternal Aunt"
                LineageSide.MATERNAL -> if (isMale) "الخال" to "Maternal Uncle" else "الخالة" to "Maternal Aunt"
                LineageSide.UNKNOWN -> if (isMale) "العم / الخال" to "Uncle" else "العمة / الخالة" to "Aunt"
            }
            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = ar,
                englishTitle = en,
                arabicExplanation = "هذا الشخص هو $ar (${target.fullName}).",
                englishExplanation = "This person is your ${en.lowercase()}.",
                pathNames = listOfNotNull(source.fullName, lcaName.takeIf { it.isNotBlank() }, target.fullName)
            )
        }

        // Nephew / Niece (dSource == 1, dTarget == 2)
        if (dSource == 1 && dTarget == 2) {
            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = if (isMale) "ابن الأخ / الأخت" else "بنت الأخ / الأخت",
                englishTitle = if (isMale) "Nephew" else "Niece",
                arabicExplanation = "${target.fullName} هو ${if (isMale) "ابن شقيق/شقيقة" else "بنت شقيق/شقيقة"} ${source.fullName}.",
                englishExplanation = "This person is your ${if (isMale) "nephew" else "niece"}.",
                pathNames = listOfNotNull(source.fullName, lcaName.takeIf { it.isNotBlank() }, target.fullName)
            )
        }

        // First Cousin (dSource == 2, dTarget == 2)
        if (dSource == 2 && dTarget == 2) {
            val ar = when (side) {
                LineageSide.PATERNAL -> if (isMale) "ابن العم / العمة من جهة الأب" else "بنت العم / العمة من جهة الأب"
                LineageSide.MATERNAL -> if (isMale) "ابن الخال / الخالة من جهة الأم" else "بنت الخال / الخالة من جهة الأم"
                LineageSide.UNKNOWN -> if (isMale) "ابن العم أو الخال" else "بنت العم أو الخال"
            }
            val en = when (side) {
                LineageSide.PATERNAL -> "Paternal Cousin"
                LineageSide.MATERNAL -> "Maternal Cousin"
                LineageSide.UNKNOWN -> "First Cousin"
            }
            return RelationshipResult(
                isIncomplete = false,
                arabicTitle = ar,
                englishTitle = en,
                arabicExplanation = "هذا الشخص $ar.",
                englishExplanation = "This person is your ${en.lowercase()}.",
                pathNames = listOfNotNull(source.fullName, lcaName.takeIf { it.isNotBlank() }, target.fullName)
            )
        }

        // General nth Cousin / Removed
        val degree = minOf(dSource, dTarget) - 1
        val removed = kotlin.math.abs(dSource - dTarget)
        val en = buildString {
            append("${ordinal(degree)} Cousin")
            if (removed > 0) append(" ($removed× removed)")
        }
        val ar = if (removed == 0) {
            "قرابة من الدرجة $degree (عبر الجد المشترك $lcaName)"
        } else {
            "قرابة عائلية ممتدة (بفارق $removed جيل عبر $lcaName)"
        }
        return RelationshipResult(
            isIncomplete = false,
            arabicTitle = ar,
            englishTitle = en,
            arabicExplanation = "يرتبط ${target.fullName} بـ ${source.fullName} عبر الجد المشترك $lcaName.",
            englishExplanation = "This person is your $en via common ancestor $lcaName.",
            pathNames = listOfNotNull(source.fullName, lcaName.takeIf { it.isNotBlank() }, target.fullName)
        )
    }

    private fun ordinal(n: Int): String = when (n) {
        1 -> "First"
        2 -> "Second"
        3 -> "Third"
        4 -> "Fourth"
        else -> "${n}th"
    }

    private fun shortestUndirectedPath(
        startId: String,
        endId: String,
        parentsOf: Map<String, Set<String>>,
        childrenOf: Map<String, Set<String>>,
        spousesOf: Map<String, Set<String>>,
        siblingsOf: Map<String, Set<String>>
    ): List<String>? {
        val visited = mutableSetOf(startId)
        val queue = ArrayDeque<List<String>>()
        queue.add(listOf(startId))

        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            val curr = path.last()
            if (curr == endId) return path

            val neighbors = buildSet {
                parentsOf[curr]?.let { addAll(it) }
                childrenOf[curr]?.let { addAll(it) }
                spousesOf[curr]?.let { addAll(it) }
                siblingsOf[curr]?.let { addAll(it) }
            }
            for (next in neighbors) {
                if (visited.add(next)) {
                    queue.add(path + next)
                }
            }
        }
        return null
    }
}
