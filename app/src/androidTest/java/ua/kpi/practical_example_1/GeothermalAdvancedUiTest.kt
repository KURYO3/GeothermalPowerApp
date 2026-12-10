package ua.kpi.practical_example_1.pw6.lab25

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ua.kpi.practical_example_1.pw6.lab25.composables.AdvancedApp
import ua.kpi.practical_example_1.pw6.lab25.data.GeothermalForecastCalculator
import ua.kpi.practical_example_1.pw6.lab25.data.GeothermalTelemetrySource
import ua.kpi.practical_example_1.ui.theme.GeothermalPowerTheme

private class UiMockTelemetrySource : GeothermalTelemetrySource {
    override suspend fun fetchCalibrationFactor(): Double = 1.0
    override fun getDefaultTemperatureC(): Double = 200.0
    override fun getDefaultFlowRateKgS(): Double = 25.0
    override fun getDefaultEfficiencyPercent(): Double = 20.0
}

@RunWith(AndroidJUnit4::class)
class GeothermalAdvancedUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun launchScreen() {
        val mockCalculator = GeothermalForecastCalculator(UiMockTelemetrySource())
        composeRule.setContent {
            GeothermalPowerTheme {
                AdvancedApp(calculator = mockCalculator)
            }
        }
    }

    @Test
    fun testInputAndCalculateDisplaysExpectedPower() {
        launchScreen()

        composeRule.onNodeWithTag("temp_input").performTextInput("200")
        composeRule.onNodeWithTag("flow_input").performTextInput("25")
        composeRule.onNodeWithTag("efficiency_input").performTextInput("20")
        composeRule.onNodeWithTag("calculate_button").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("result_text")
            .assertIsDisplayed()
            .assertTextContains("2720.90 кВт", substring = true)
        composeRule.onNodeWithTag("status_text")
            .assertIsDisplayed()
            .assertTextContains("Штатний режим", substring = true)
    }

    @Test
    fun testEmptyFieldsUseMockDefaultValues() {
        launchScreen()

        composeRule.onNodeWithTag("calculate_button").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("result_text")
            .assertIsDisplayed()
            .assertTextContains("2720.90 кВт", substring = true)
    }

    @Test
    fun testNegativeInputShowsValidationError() {
        launchScreen()

        composeRule.onNodeWithTag("temp_input").performTextInput("-50")
        composeRule.onNodeWithTag("calculate_button").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("error_text")
            .assertIsDisplayed()
            .assertTextContains("не може бути від'ємним", substring = true)
    }

    @Test
    fun testNonFiniteInputShowsValidationErrorWithoutCrash() {
        launchScreen()

        composeRule.onNodeWithTag("temp_input").performTextInput("NaN")
        composeRule.onNodeWithTag("flow_input").performTextInput("Infinity")
        composeRule.onNodeWithTag("calculate_button").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("error_text")
            .assertIsDisplayed()
            .assertTextContains("скінченне число", substring = true)
    }

    @Test
    fun testNavigationBetweenCalculatorAndHistoryScreens() {
        launchScreen()

        composeRule.onNodeWithTag("temp_input").performTextInput("245")
        composeRule.onNodeWithTag("flow_input").performTextInput("20")
        composeRule.onNodeWithTag("efficiency_input").performTextInput("15")
        composeRule.onNodeWithTag("calculate_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_header").assertIsDisplayed()
        composeRule.onNodeWithTag("history_list").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_calc_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calculate_button").assertIsDisplayed()
    }
}