package com.example.androidapp

import com.example.androidapp.core.SystemCore
import com.example.androidapp.data.AppCategory
import com.example.androidapp.data.OsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OsUnitTests {

    @Test
    fun batteryFormatter_handlesChargingAndClamping() {
        assertEquals("⚡ 85%", SystemCore.formatBatteryStatus(85, true))
        assertEquals("100%", SystemCore.formatBatteryStatus(140, false))
        assertEquals("0%", SystemCore.formatBatteryStatus(-10, false))
    }

    @Test
    fun stopwatchAndCountdownFormatter_formatsCorrectly() {
        assertEquals("01:05.25", SystemCore.formatStopwatch(65_250L))
        assertEquals("01:30", SystemCore.formatCountdown(90))
        assertEquals("00:00", SystemCore.formatCountdown(-5))
    }

    @Test
    fun calculatorEngine_performsBasicArithmeticAndDivisionByZero() {
        val calc = SystemCore.CalculatorEngine()
        calc.inputDigit("1")
        calc.inputDigit("2")
        calc.setOperator("+")
        calc.inputDigit("8")
        assertEquals("20", calc.evaluate())

        calc.setOperator("÷")
        calc.inputDigit("0")
        assertEquals("Error", calc.evaluate())
    }

    @Test
    fun spotlightFilterAndGrouping_returnsExpectedApps() {
        val results = OsCatalog.filterApps("calc")
        assertEquals(1, results.size)
        assertEquals("Calculator", results.first().name)

        val grouped = OsCatalog.groupByCategory()
        assertTrue(grouped.containsKey(AppCategory.SYSTEM))
        assertTrue(grouped.containsKey(AppCategory.UTILITIES))
    }
}
