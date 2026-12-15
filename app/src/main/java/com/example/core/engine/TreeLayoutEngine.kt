package com.example.core.engine

import com.example.core.model.FamilyMember
import com.example.core.model.FamilyRelationship
import com.example.core.model.RelationshipType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class TreeDisplayMode { CLASSIC, NETWORK }

enum class GenerationFilter {
    ALL, GRANDPARENTS, PARENTS, CHILDREN, GRANDCHILDREN, GREAT_GRANDCHILDREN
}

data class TreeNodeLayout(
    val member: FamilyMember,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val generation: Int,
    val isCollapsed: Boolean,
    val hiddenDescendantsCount: Int,
    val hasChildren: Boolean,
    val spouseIds: List<String>
)

data class TreeEdgeLayout(
    val fromId: String,
    val toId: String,
    val type: RelationshipType,
    val fromX: Float,
    val fromY: Float,
    val toX: Float,
    val toY: Float
)

data class TreeLayoutResult(
    val nodes: List<TreeNodeLayout>,
    val edges: List<TreeEdgeLayout>,
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val maxGeneration: Int
) {
    val totalWidth: Float get() = max(1f, maxX - minX)
    val totalHeight: Float get() = max(1f, maxY - minY)
}

object TreeLayoutEngine {

    private const val NODE_WIDTH = 196f
    private const val NODE_HEIGHT = 114f
    private const val HORIZONTAL_GAP = 36f
    private const val SPOUSE_GAP = 28f
    private const val GENERATION_VERTICAL_GAP = 128f

    fun computeLayout(
        members: List<FamilyMember>,
        relationships: List<FamilyRelationship>,
        collapsedMemberIds: Set<String> = emptySet(),
        displayMode: TreeDisplayMode = TreeDisplayMode.CLASSIC,
        generationFilter: GenerationFilter = GenerationFilter.ALL,
        selectedMemberId: String? = null
    ): TreeLayoutResult {
        if (members.isEmpty()) {
            return TreeLayoutResult(emptyList(), emptyList(), 0f, 400f, 0f, 400f, 0)
        }

        val memberById = members.associateBy { it.id }
        val childrenMap = mutableMapOf<String, MutableSet<String>>()
        val parentsMap = mutableMapOf<String, MutableSet<String>>()
        val spousesMap = mutableMapOf<String, MutableSet<String>>()

        for (rel in relationships) {
            if (!memberById.containsKey(rel.sourceMemberId) || !memberById.containsKey(rel.targetMemberId)) continue
            when (rel.typeEnum()) {
                RelationshipType.PARENT_CHILD -> {
                    childrenMap.getOrPut(rel.sourceMemberId) { linkedSetOf() }.add(rel.targetMemberId)
                    parentsMap.getOrPut(rel.targetMemberId) { linkedSetOf() }.add(rel.sourceMemberId)
                }
                RelationshipType.SPOUSE -> {
                    spousesMap.getOrPut(rel.sourceMemberId) { linkedSetOf() }.add(rel.targetMemberId)
                    spousesMap.getOrPut(rel.targetMemberId) { linkedSetOf() }.add(rel.sourceMemberId)
                }
                RelationshipType.SIBLING -> Unit
            }
        }

        // Compute normalized generations (0 = oldest roots)
        val rawGenerations = computeGenerations(members, childrenMap, parentsMap, spousesMap)
        val minGen = rawGenerations.values.minOrNull() ?: 0
        val generations = rawGenerations.mapValues { (_, g) -> g - minGen }
        val maxGen = generations.values.maxOrNull() ?: 0

        // Determine visible members respecting collapse state
        val hiddenIds = mutableSetOf<String>()
        fun markDescendantsHidden(parentId: String) {
            val queue = ArrayDeque<String>()
            childrenMap[parentId]?.forEach { queue.add(it) }
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                if (hiddenIds.add(curr)) {
                    childrenMap[curr]?.forEach { queue.add(it) }
                }
            }
        }
        for (collapsedId in collapsedMemberIds) {
            if (memberById.containsKey(collapsedId)) {
                markDescendantsHidden(collapsedId)
            }
        }

        fun countAllDescendants(memberId: String): Int {
            val visited = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            childrenMap[memberId]?.forEach { queue.add(it) }
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                if (visited.add(curr)) {
                    childrenMap[curr]?.forEach { queue.add(it) }
                }
            }
            return visited.size
        }

        val filterPredicate: (Int) -> Boolean = when (generationFilter) {
            GenerationFilter.ALL -> { _ -> true }
            GenerationFilter.GRANDPARENTS -> { g -> g == 0 }
            GenerationFilter.PARENTS -> { g -> g == 1 || (maxGen == 0 && g == 0) }
            GenerationFilter.CHILDREN -> { g -> g == 2 }
            GenerationFilter.GRANDCHILDREN -> { g -> g == 3 }
            GenerationFilter.GREAT_GRANDCHILDREN -> { g -> g >= 4 }
        }

        val visibleMembers = members.filter { m ->
            m.id !in hiddenIds && filterPredicate(generations[m.id] ?: 0)
        }

        if (visibleMembers.isEmpty()) {
            return TreeLayoutResult(emptyList(), emptyList(), 0f, 400f, 0f, 400f, maxGen)
        }

        val visibleIds = visibleMembers.map { it.id }.toSet()

        val placedPositions: Map<String, Pair<Float, Float>> = when (displayMode) {
            TreeDisplayMode.CLASSIC -> layoutClassicHierarchical(
                visibleMembers = visibleMembers,
                visibleIds = visibleIds,
                generations = generations,
                childrenMap = childrenMap,
                parentsMap = parentsMap,
                spousesMap = spousesMap
            )
            TreeDisplayMode.NETWORK -> layoutNetworkGraph(
                visibleMembers = visibleMembers,
                visibleIds = visibleIds,
                generations = generations,
                childrenMap = childrenMap,
                spousesMap = spousesMap,
                focusId = selectedMemberId
            )
        }

        val nodeLayouts = visibleMembers.map { m ->
            val (cx, cy) = placedPositions[m.id] ?: (0f to 0f)
            val isCollapsed = m.id in collapsedMemberIds
            val childCount = childrenMap[m.id]?.size ?: 0
            TreeNodeLayout(
                member = m,
                x = cx,
                y = cy,
                width = NODE_WIDTH,
                height = NODE_HEIGHT,
                generation = generations[m.id] ?: 0,
                isCollapsed = isCollapsed,
                hiddenDescendantsCount = if (isCollapsed) countAllDescendants(m.id) else 0,
                hasChildren = childCount > 0,
                spouseIds = spousesMap[m.id]?.filter { it in visibleIds } ?: emptyList()
            )
        }

        val nodeMap = nodeLayouts.associateBy { it.member.id }
        val edges = mutableListOf<TreeEdgeLayout>()
        val seenUndirected = mutableSetOf<String>()

        for (rel in relationships) {
            val from = nodeMap[rel.sourceMemberId] ?: continue
            val to = nodeMap[rel.targetMemberId] ?: continue
            when (rel.typeEnum()) {
                RelationshipType.PARENT_CHILD -> {
                    edges.add(
                        TreeEdgeLayout(
                            fromId = from.member.id,
                            toId = to.member.id,
                            type = RelationshipType.PARENT_CHILD,
                            fromX = from.x,
                            fromY = from.y + NODE_HEIGHT / 2f,
                            toX = to.x,
                            toY = to.y - NODE_HEIGHT / 2f
                        )
                    )
                }
                RelationshipType.SPOUSE, RelationshipType.SIBLING -> {
                    val key = listOf(from.member.id, to.member.id, rel.relationshipType).sorted().joinToString(":")
                    if (seenUndirected.add(key)) {
                        edges.add(
                            TreeEdgeLayout(
                                fromId = from.member.id,
                                toId = to.member.id,
                                type = rel.typeEnum(),
                                fromX = from.x,
                                fromY = from.y,
                                toX = to.x,
                                toY = to.y
                            )
                        )
                    }
                }
            }
        }

        val minX = (nodeLayouts.minOfOrNull { it.x - it.width / 2f } ?: 0f) - 120f
        val maxX = (nodeLayouts.maxOfOrNull { it.x + it.width / 2f } ?: 400f) + 120f
        val minY = (nodeLayouts.minOfOrNull { it.y - it.height / 2f } ?: 0f) - 120f
        val maxY = (nodeLayouts.maxOfOrNull { it.y + it.height / 2f } ?: 400f) + 120f

        return TreeLayoutResult(
            nodes = nodeLayouts,
            edges = edges,
            minX = minX,
            maxX = maxX,
            minY = minY,
            maxY = maxY,
            maxGeneration = maxGen
        )
    }

    private fun computeGenerations(
        members: List<FamilyMember>,
        childrenMap: Map<String, Set<String>>,
        parentsMap: Map<String, Set<String>>,
        spousesMap: Map<String, Set<String>>
    ): Map<String, Int> {
        val genMap = mutableMapOf<String, Int>()
        val roots = members.filter { parentsMap[it.id].isNullOrEmpty() }
            .ifEmpty { listOf(members.minByOrNull { it.generationHint } ?: members.first()) }

        val queue = ArrayDeque<String>()
        for (root in roots) {
            if (!genMap.containsKey(root.id)) {
                genMap[root.id] = root.generationHint.toInt()
                queue.add(root.id)
            }
        }

        // Propagate generations cleanly with cycle protection
        var iterations = 0
        val maxIterations = max(20, members.size * 6)
        while (queue.isNotEmpty() && iterations < maxIterations) {
            iterations++
            val currentId = queue.removeFirst()
            val currGen = genMap[currentId] ?: 0

            spousesMap[currentId]?.forEach { spouseId ->
                if (!genMap.containsKey(spouseId)) {
                    genMap[spouseId] = currGen
                    queue.add(spouseId)
                }
            }
            childrenMap[currentId]?.forEach { childId ->
                val expectedChildGen = currGen + 1
                val prev = genMap[childId]
                if (prev == null || expectedChildGen > prev) {
                    genMap[childId] = expectedChildGen
                    queue.add(childId)
                }
            }
        }

        // Fallback for disconnected members
        for (m in members) {
            if (!genMap.containsKey(m.id)) {
                genMap[m.id] = m.generationHint.toInt()
            }
        }
        return genMap
    }

    private fun layoutClassicHierarchical(
        visibleMembers: List<FamilyMember>,
        visibleIds: Set<String>,
        generations: Map<String, Int>,
        childrenMap: Map<String, Set<String>>,
        parentsMap: Map<String, Set<String>>,
        spousesMap: Map<String, Set<String>>
    ): Map<String, Pair<Float, Float>> {
        val positions = mutableMapOf<String, Pair<Float, Float>>()

        // Build primary spanning forest from roots so every node gets a non-overlapping subtree slot
        val visited = mutableSetOf<String>()
        val orderedRoots = visibleMembers
            .filter { (parentsMap[it.id]?.count { p -> p in visibleIds } ?: 0) == 0 }
            .sortedBy { generations[it.id] ?: 0 }

        data class UnitNode(
            val primaryId: String,
            val spouseIds: List<String>,
            val childUnits: List<UnitNode>,
            var subtreeWidth: Float = 0f
        )

        fun buildUnit(memberId: String): UnitNode? {
            if (!visited.add(memberId) || memberId !in visibleIds) return null
            val activeSpouses = spousesMap[memberId]
                ?.filter { it in visibleIds && (parentsMap[it]?.none { p -> p in visibleIds } ?: true) && visited.add(it) }
                ?: emptyList()

            val combinedChildren = linkedSetOf<String>()
            childrenMap[memberId]?.filter { it in visibleIds }?.forEach { combinedChildren.add(it) }
            activeSpouses.forEach { sp ->
                childrenMap[sp]?.filter { it in visibleIds }?.forEach { combinedChildren.add(it) }
            }

            val childUnits = combinedChildren.mapNotNull { buildUnit(it) }
            val selfWidth = (1 + activeSpouses.size) * NODE_WIDTH + activeSpouses.size * SPOUSE_GAP
            val childrenTotalWidth = if (childUnits.isEmpty()) 0f
            else childUnits.sumOf { it.subtreeWidth.toDouble() }.toFloat() +
                (childUnits.size - 1) * HORIZONTAL_GAP

            return UnitNode(
                primaryId = memberId,
                spouseIds = activeSpouses,
                childUnits = childUnits,
                subtreeWidth = max(selfWidth, childrenTotalWidth)
            )
        }

        val rootUnits = mutableListOf<UnitNode>()
        for (r in orderedRoots) {
            buildUnit(r.id)?.let { rootUnits.add(it) }
        }
        for (m in visibleMembers) {
            if (m.id !in visited) {
                buildUnit(m.id)?.let { rootUnits.add(it) }
            }
        }

        fun assignPositions(unit: UnitNode, leftX: Float) {
            val gen = generations[unit.primaryId] ?: 0
            val y = gen * (NODE_HEIGHT + GENERATION_VERTICAL_GAP)
            val centerX = leftX + unit.subtreeWidth / 2f

            val coupleCount = 1 + unit.spouseIds.size
            val coupleWidth = coupleCount * NODE_WIDTH + (coupleCount - 1) * SPOUSE_GAP
            var cursorX = centerX - coupleWidth / 2f + NODE_WIDTH / 2f

            positions[unit.primaryId] = cursorX to y
            cursorX += NODE_WIDTH + SPOUSE_GAP
            for (sp in unit.spouseIds) {
                positions[sp] = cursorX to y
                cursorX += NODE_WIDTH + SPOUSE_GAP
            }

            if (unit.childUnits.isNotEmpty()) {
                val childrenWidth = unit.childUnits.sumOf { it.subtreeWidth.toDouble() }.toFloat() +
                    (unit.childUnits.size - 1) * HORIZONTAL_GAP
                var childLeftX = centerX - childrenWidth / 2f
                for (child in unit.childUnits) {
                    assignPositions(child, childLeftX)
                    childLeftX += child.subtreeWidth + HORIZONTAL_GAP
                }
            }
        }

        var globalLeftX = 0f
        for (root in rootUnits) {
            assignPositions(root, globalLeftX)
            globalLeftX += root.subtreeWidth + HORIZONTAL_GAP * 2f
        }

        return positions
    }

    private fun layoutNetworkGraph(
        visibleMembers: List<FamilyMember>,
        visibleIds: Set<String>,
        generations: Map<String, Int>,
        childrenMap: Map<String, Set<String>>,
        spousesMap: Map<String, Set<String>>,
        focusId: String?
    ): Map<String, Pair<Float, Float>> {
        val positions = mutableMapOf<String, Pair<Float, Float>>()
        val byGen = visibleMembers.groupBy { generations[it.id] ?: 0 }.toSortedMap()

        if (byGen.size <= 1) {
            val list = visibleMembers
            val radius = max(180f, list.size * 52f)
            list.forEachIndexed { idx, m ->
                val angle = (2.0 * PI * idx / max(1, list.size)) - PI / 2.0
                positions[m.id] = (cos(angle) * radius).toFloat() to (sin(angle) * radius).toFloat()
            }
            return positions
        }

        // Concentric / organic layered arcs around root or focused generation
        val rootCenter = visibleMembers.firstOrNull { it.id == focusId }
            ?: byGen.values.firstOrNull()?.firstOrNull()

        byGen.forEach { (gen, group) ->
            if (gen == 0 && group.size <= 2) {
                val spacing = NODE_WIDTH + 40f
                val startX = -((group.size - 1) * spacing) / 2f
                group.forEachIndexed { i, m ->
                    positions[m.id] = (startX + i * spacing) to 0f
                }
            } else {
                val radius = gen * 240f + if (rootCenter != null) 40f else 0f
                val arcSpan = minOf(PI * 1.4, max(PI * 0.65, group.size * 0.38))
                val startAngle = (PI / 2.0) - arcSpan / 2.0
                group.forEachIndexed { idx, m ->
                    val fraction = if (group.size == 1) 0.5 else idx.toDouble() / (group.size - 1)
                    val angle = startAngle + fraction * arcSpan
                    val x = (cos(angle) * radius * 1.35).toFloat()
                    val y = (sin(angle) * radius * 0.95).toFloat() + gen * 45f
                    positions[m.id] = x to y
                }
            }
        }
        return positions
    }
}
