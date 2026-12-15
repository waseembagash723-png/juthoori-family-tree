package com.example

import com.example.core.engine.GenerationFilter
import com.example.core.engine.RelationshipEngine
import com.example.core.engine.TreeDisplayMode
import com.example.core.engine.TreeLayoutEngine
import com.example.core.model.FamilyMember
import com.example.core.model.FamilyRelationship
import com.example.core.model.MemberGender
import com.example.core.model.RelationshipType
import org.junit.Assert.*
import org.junit.Test

class RelationshipAndTreeEngineTest {

    private fun sampleMembers(): List<FamilyMember> = listOf(
        FamilyMember(id = "gf", fullName = "إبراهيم الجد", gender = MemberGender.MALE.name, birthYear = 1920),
        FamilyMember(id = "gm", fullName = "فاطمة الجدة", gender = MemberGender.FEMALE.name, birthYear = 1925),
        FamilyMember(id = "f", fullName = "أحمد الأب", gender = MemberGender.MALE.name, birthYear = 1955),
        FamilyMember(id = "u", fullName = "خالد العم", gender = MemberGender.MALE.name, birthYear = 1958),
        FamilyMember(id = "s", fullName = "محمد الابن", gender = MemberGender.MALE.name, birthYear = 1985),
        FamilyMember(id = "d", fullName = "سارة الأخت", gender = MemberGender.FEMALE.name, birthYear = 1988),
        FamilyMember(id = "c", fullName = "عمر ابن العم", gender = MemberGender.MALE.name, birthYear = 1987),
        FamilyMember(id = "iso", fullName = "منفصل", gender = MemberGender.MALE.name, birthYear = 1990)
    )

    private fun sampleRelationships(): List<FamilyRelationship> = listOf(
        FamilyRelationship(id = "r1", sourceMemberId = "gf", targetMemberId = "gm", relationshipType = RelationshipType.SPOUSE.name),
        FamilyRelationship(id = "r2", sourceMemberId = "gf", targetMemberId = "f", relationshipType = RelationshipType.PARENT_CHILD.name),
        FamilyRelationship(id = "r3", sourceMemberId = "gf", targetMemberId = "u", relationshipType = RelationshipType.PARENT_CHILD.name),
        FamilyRelationship(id = "r4", sourceMemberId = "f", targetMemberId = "s", relationshipType = RelationshipType.PARENT_CHILD.name),
        FamilyRelationship(id = "r5", sourceMemberId = "f", targetMemberId = "d", relationshipType = RelationshipType.PARENT_CHILD.name),
        FamilyRelationship(id = "r6", sourceMemberId = "u", targetMemberId = "c", relationshipType = RelationshipType.PARENT_CHILD.name)
    )

    @Test
    fun calculates_parent_child_grandparent_and_cousin_in_arabic_and_english() {
        val members = sampleMembers()
        val rels = sampleRelationships()

        // Father of son
        val father = RelationshipEngine.calculate("s", "f", members, rels)
        assertFalse(father.isIncomplete)
        assertEquals("Father", father.englishTitle)
        assertEquals("الأب", father.arabicTitle)

        // Grandfather of son
        val grandfather = RelationshipEngine.calculate("s", "gf", members, rels)
        assertFalse(grandfather.isIncomplete)
        assertEquals("Paternal Grandfather", grandfather.englishTitle)
        assertEquals("الجد من جهة الأب", grandfather.arabicTitle)

        // Paternal uncle
        val uncle = RelationshipEngine.calculate("s", "u", members, rels)
        assertFalse(uncle.isIncomplete)
        assertEquals("Paternal Uncle", uncle.englishTitle)
        assertEquals("العم", uncle.arabicTitle)

        // Sister
        val sister = RelationshipEngine.calculate("s", "d", members, rels)
        assertFalse(sister.isIncomplete)
        assertEquals("Sister", sister.englishTitle)
        assertEquals("أخت", sister.arabicTitle)

        // Cousin
        val cousin = RelationshipEngine.calculate("s", "c", members, rels)
        assertFalse(cousin.isIncomplete)
        assertEquals("Paternal Cousin", cousin.englishTitle)

        // Unconnected node never fabricates a relationship
        val incomplete = RelationshipEngine.calculate("s", "iso", members, rels)
        assertTrue(incomplete.isIncomplete)
    }

    @Test
    fun tree_layout_assigns_generations_collapses_and_filters() {
        val members = sampleMembers().filter { it.id != "iso" }
        val rels = sampleRelationships()

        val full = TreeLayoutEngine.computeLayout(members, rels, displayMode = TreeDisplayMode.CLASSIC)
        assertEquals(7, full.nodes.size)
        assertEquals(2, full.maxGeneration)
        val genById = full.nodes.associate { it.member.id to it.generation }
        assertEquals(0, genById["gf"])
        assertEquals(1, genById["f"])
        assertEquals(2, genById["s"])

        // Collapse father's branch hides his 2 children
        val collapsed = TreeLayoutEngine.computeLayout(members, rels, collapsedMemberIds = setOf("f"))
        val collapsedIds = collapsed.nodes.map { it.member.id }.toSet()
        assertFalse("s" in collapsedIds)
        assertFalse("d" in collapsedIds)
        val fatherNode = collapsed.nodes.first { it.member.id == "f" }
        assertEquals(2, fatherNode.hiddenDescendantsCount)

        // Generation filter: PARENTS only
        val parentsOnly = TreeLayoutEngine.computeLayout(members, rels, generationFilter = GenerationFilter.PARENTS)
        assertTrue(parentsOnly.nodes.all { it.generation == 1 })

        // Network radial mode places nodes around selected focal member
        val network = TreeLayoutEngine.computeLayout(members, rels, displayMode = TreeDisplayMode.NETWORK, selectedMemberId = "gf")
        assertEquals(7, network.nodes.size)
    }
}
