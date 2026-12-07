package com.example

import com.example.domain.UnitConverter
import com.example.model.PressureUnit
import com.example.model.WindSpeedUnit
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitConverterTest {

  @Test
  fun `cycleWindUnit cycles through kt mps and kph`() {
    assertEquals(WindSpeedUnit.MPS, UnitConverter.cycleWindUnit(WindSpeedUnit.KT))
    assertEquals(WindSpeedUnit.KPH, UnitConverter.cycleWindUnit(WindSpeedUnit.MPS))
    assertEquals(WindSpeedUnit.KT, UnitConverter.cycleWindUnit(WindSpeedUnit.KPH))
  }

  @Test
  fun `cyclePressureUnit toggles between hPa and inHg`() {
    assertEquals(PressureUnit.INHG, UnitConverter.cyclePressureUnit(PressureUnit.HPA))
    assertEquals(PressureUnit.HPA, UnitConverter.cyclePressureUnit(PressureUnit.INHG))
  }

  @Test
  fun `wind speed conversions from knots to mps and kph are accurate`() {
    assertEquals(10, UnitConverter.formatWindSpeedValue(10, WindSpeedUnit.KT))
    assertEquals(5, UnitConverter.formatWindSpeedValue(10, WindSpeedUnit.MPS))
    assertEquals(19, UnitConverter.formatWindSpeedValue(10, WindSpeedUnit.KPH))
    assertEquals(7, UnitConverter.formatWindSpeedValue(4, WindSpeedUnit.KPH))
  }

  @Test
  fun `pressure primary formatting switches cleanly between hPa and inHg`() {
    val (hpaVal, hpaUnit) = UnitConverter.formatPressurePrimary(
      hpa = 1023,
      inHg = null,
      unit = PressureUnit.HPA,
      locale = Locale.US,
    )
    assertEquals("1023", hpaVal)
    assertEquals("гПа", hpaUnit)

    val (inHgVal, inHgUnit) = UnitConverter.formatPressurePrimary(
      hpa = 1023,
      inHg = null,
      unit = PressureUnit.INHG,
      locale = Locale.US,
    )
    assertEquals("30.21", inHgVal)
    assertEquals("дм", inHgUnit)
  }

  @Test
  fun `temperature conversions between celsius fahrenheit and kelvin are accurate`() {
    assertEquals(-40.0, UnitConverter.convertTemperature(-40.0, UnitConverter.TemperatureUnit.CELSIUS, UnitConverter.TemperatureUnit.FAHRENHEIT), 0.01)
    assertEquals(273.15, UnitConverter.convertTemperature(0.0, UnitConverter.TemperatureUnit.CELSIUS, UnitConverter.TemperatureUnit.KELVIN), 0.01)
    assertEquals(15.0, UnitConverter.convertTemperature(59.0, UnitConverter.TemperatureUnit.FAHRENHEIT, UnitConverter.TemperatureUnit.CELSIUS), 0.01)
  }

  @Test
  fun `distance angle and mph speed conversions are accurate`() {
    assertEquals(3280.84, UnitConverter.convertLength(1000.0, UnitConverter.LengthUnit.METERS, UnitConverter.LengthUnit.FEET), 0.5)
    assertEquals(1852.0, UnitConverter.convertLength(1.0, UnitConverter.LengthUnit.NAUTICAL_MILES, UnitConverter.LengthUnit.METERS), 0.1)
    assertEquals(1.609, UnitConverter.convertLength(1.0, UnitConverter.LengthUnit.STATUTE_MILES, UnitConverter.LengthUnit.KILOMETERS), 0.01)

    assertEquals(Math.PI, UnitConverter.convertAngle(180.0, UnitConverter.AngleUnit.DEGREES, UnitConverter.AngleUnit.RADIANS), 0.0001)
    assertEquals(180.0, UnitConverter.convertAngle(Math.PI, UnitConverter.AngleUnit.RADIANS, UnitConverter.AngleUnit.DEGREES), 0.01)
    assertEquals(170.0, UnitConverter.reciprocalCourse(350.0), 0.01)
    assertEquals(360.0, UnitConverter.reciprocalCourse(180.0), 0.01)

    assertEquals(23.02, UnitConverter.convertSpeedAdvanced(20.0, UnitConverter.SpeedCalcUnit.KNOTS, UnitConverter.SpeedCalcUnit.MPH), 0.1)
  }
}
