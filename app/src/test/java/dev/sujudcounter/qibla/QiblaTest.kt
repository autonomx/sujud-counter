package dev.sujudcounter.qibla

import org.junit.Assert.assertEquals
import org.junit.Test

class QiblaTest {
    // Reference bearings: widely published great-circle Qibla directions.
    @Test fun `new york`() = assertEquals(58.48, Qibla.bearing(40.7128, -74.0060), 0.3)
    @Test fun `london`() = assertEquals(118.99, Qibla.bearing(51.5074, -0.1278), 0.3)
    @Test fun `tehran points south-west`() = assertEquals(218.0, Qibla.bearing(35.6892, 51.3890), 2.0)

    @Test fun `delta wraps around north`() {
        assertEquals(20.0, Qibla.delta(10.0, 350.0), 1e-9)
        assertEquals(-20.0, Qibla.delta(350.0, 10.0), 1e-9)
    }

    @Test fun `distance tehran to kaaba is about 1900 km`() =
        assertEquals(1900.0, Qibla.distanceKm(35.6892, 51.3890), 80.0)
}
