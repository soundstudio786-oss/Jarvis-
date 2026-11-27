package com.example

import com.example.domain.model.CommandMode
import com.example.domain.model.Department
import com.example.domain.model.TaskPriority
import com.example.domain.model.WorkspaceDepartment
import com.example.domain.voice.VoiceCommandIntent
import com.example.domain.voice.VoiceCommandInterpreter
import com.example.ui.navigation.JarvisNavigationState
import com.example.ui.navigation.JarvisNavigator
import com.example.ui.navigation.JarvisRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DepartmentNavAndVoiceIntelligenceTest {

    @Test
    fun `state-managed navigation pushes pops and updates departments cleanly`() {
        val initial = JarvisNavigationState()
        assertEquals(JarvisRoute.COMMAND, initial.currentRoute)
        assertEquals(WorkspaceDepartment.PERSONAL, initial.activeDepartment)
        assertFalse(initial.canNavigateBack)

        val inTasks = JarvisNavigator.navigateTo(initial, JarvisRoute.TASKS)
        assertEquals(JarvisRoute.TASKS, inTasks.currentRoute)
        assertTrue(inTasks.canNavigateBack)
        assertEquals(listOf(JarvisRoute.COMMAND, JarvisRoute.TASKS), inTasks.backStack)

        val inFinance = JarvisNavigator.selectDepartment(inTasks, WorkspaceDepartment.FINANCE)
        assertEquals(WorkspaceDepartment.FINANCE, inFinance.activeDepartment)
        assertEquals(JarvisRoute.TASKS, inFinance.currentRoute)

        val inSystem = JarvisNavigator.navigateTo(inFinance, JarvisRoute.SYSTEM)
        assertEquals(JarvisRoute.SYSTEM, inSystem.currentRoute)
        assertEquals(listOf(JarvisRoute.COMMAND, JarvisRoute.TASKS, JarvisRoute.SYSTEM), inSystem.backStack)

        val backToTasks = JarvisNavigator.navigateBack(inSystem)
        assertEquals(JarvisRoute.TASKS, backToTasks.currentRoute)
        assertEquals(WorkspaceDepartment.FINANCE, backToTasks.activeDepartment)

        val backToCommand = JarvisNavigator.navigateBack(backToTasks)
        assertEquals(JarvisRoute.COMMAND, backToCommand.currentRoute)
        assertFalse(backToCommand.canNavigateBack)
    }

    @Test
    fun `workspace departments match corp tasks and domains accurately`() {
        assertTrue(WorkspaceDepartment.FINANCE.matchesCorpDepartment("Finance"))
        assertTrue(WorkspaceDepartment.FINANCE.matchesCorpDepartment(Department.BUSINESS_FINANCE.title))
        assertFalse(WorkspaceDepartment.FINANCE.matchesCorpDepartment(Department.DEVELOPMENT.title))

        assertTrue(WorkspaceDepartment.DEVELOPMENT.matchesCorpDepartment("Development"))
        assertTrue(WorkspaceDepartment.DEVELOPMENT.matchesCorpDepartment(Department.DEVELOPMENT.title))
        assertTrue(WorkspaceDepartment.EXECUTIVE.matchesCorpDepartment(Department.RESEARCH.title))
    }

    @Test
    fun `voice command interpreter parses department switches and navigation`() {
        val deptSwitch = VoiceCommandInterpreter.interpret("Switch to Finance department")
        assertTrue(deptSwitch is VoiceCommandIntent.SwitchDepartment)
        assertEquals(WorkspaceDepartment.FINANCE, (deptSwitch as VoiceCommandIntent.SwitchDepartment).department)

        val romanSwitch = VoiceCommandInterpreter.interpret("development workspace kholo")
        assertTrue(romanSwitch is VoiceCommandIntent.SwitchDepartment)
        assertEquals(WorkspaceDepartment.DEVELOPMENT, (romanSwitch as VoiceCommandIntent.SwitchDepartment).department)

        val navTasks = VoiceCommandInterpreter.interpret("Open task manager")
        assertTrue(navTasks is VoiceCommandIntent.Navigate)
        assertEquals(JarvisRoute.TASKS, (navTasks as VoiceCommandIntent.Navigate).route)

        val navBack = VoiceCommandInterpreter.interpret("wapas jao")
        assertTrue(navBack is VoiceCommandIntent.Navigate)
        assertTrue((navBack as VoiceCommandIntent.Navigate).goBack)
    }

    @Test
    fun `voice command interpreter parses add complete list tasks and memory`() {
        val addFinance = VoiceCommandInterpreter.interpret("Add high priority Finance task review Q4 budget")
        assertTrue(addFinance is VoiceCommandIntent.AddTask)
        val parsedAdd = addFinance as VoiceCommandIntent.AddTask
        assertEquals("review Q4 budget", parsedAdd.title)
        assertEquals(TaskPriority.HIGH, parsedAdd.priority)
        assertEquals(WorkspaceDepartment.FINANCE, parsedAdd.department)
        assertFalse(parsedAdd.runWithAi)

        val addDevAi = VoiceCommandInterpreter.interpret("Create development task fix auth crash with AI")
        assertTrue(addDevAi is VoiceCommandIntent.AddTask)
        val parsedAiTask = addDevAi as VoiceCommandIntent.AddTask
        assertEquals(WorkspaceDepartment.DEVELOPMENT, parsedAiTask.department)
        assertTrue(parsedAiTask.runWithAi)

        val complete = VoiceCommandInterpreter.interpret("Mark review Q4 budget done")
        assertTrue(complete is VoiceCommandIntent.CompleteTask)
        assertEquals("review Q4 budget", (complete as VoiceCommandIntent.CompleteTask).query)

        val listTasks = VoiceCommandInterpreter.interpret("Show my finance tasks")
        assertTrue(listTasks is VoiceCommandIntent.ListTasks)
        assertEquals(WorkspaceDepartment.FINANCE, (listTasks as VoiceCommandIntent.ListTasks).department)

        val mem = VoiceCommandInterpreter.interpret("Remember that server port is 8085")
        assertTrue(mem is VoiceCommandIntent.SaveMemory)
        assertEquals("server port is 8085", (mem as VoiceCommandIntent.SaveMemory).content)
    }

    @Test
    fun `voice command interpreter handles modes COO emergency stop and AI conversation`() {
        val stop = VoiceCommandInterpreter.interpret("Emergency stop")
        assertTrue(stop is VoiceCommandIntent.EmergencyStop)

        val mode = VoiceCommandInterpreter.interpret("Switch to deep think mode")
        assertTrue(mode is VoiceCommandIntent.SwitchCommandMode)
        assertEquals(CommandMode.THINK, (mode as VoiceCommandIntent.SwitchCommandMode).mode)

        val coo = VoiceCommandInterpreter.interpret("Delegate to COO launch our mobile app")
        assertTrue(coo is VoiceCommandIntent.DelegateToCoo)
        assertEquals("launch our mobile app", (coo as VoiceCommandIntent.DelegateToCoo).objective)

        val query = VoiceCommandInterpreter.interpret("Explain our software architecture options")
        assertTrue(query is VoiceCommandIntent.ConversationPrompt)
        assertEquals(WorkspaceDepartment.DEVELOPMENT, (query as VoiceCommandIntent.ConversationPrompt).inferredDepartment)

        val generic = VoiceCommandInterpreter.interpret("Assalam-o-Alaikum, how is today looking?")
        assertTrue(generic is VoiceCommandIntent.ConversationPrompt)
        assertNull((generic as VoiceCommandIntent.ConversationPrompt).inferredDepartment)
    }
}
