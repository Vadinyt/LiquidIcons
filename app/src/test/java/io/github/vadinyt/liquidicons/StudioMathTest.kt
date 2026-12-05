package io.github.vadinyt.liquidicons

import org.junit.Assert.*
import org.junit.Test

class StudioMathTest {
    @Test fun sparseMarksScaleAboveDenseMarks() {
        assertTrue(StudioMath.extent(.16,1.0,.02,100)>StudioMath.extent(.8,1.0,.2,100))
    }
    @Test fun glyphScaleRemainsInsideSafeBounds() {
        for(d in listOf(0.0,.1,.4,.7,1.0))for(a in listOf(.05,.4,1.0))
            for(g in listOf(70,100,115)) {
                val e=StudioMath.extent(d,a,.02,g)
                assertTrue(e>0.0&&e<=.72)
            }
    }
    @Test fun opticalShiftIsBounded() {
        assertEquals(0f,StudioMath.shift(20.0,20.0,2f),0f)
        assertEquals(9.2f,StudioMath.shift(200.0,0.0,5f),.001f)
        assertEquals(-9.2f,StudioMath.shift(0.0,200.0,5f),.001f)
    }
    @Test(expected=IllegalArgumentException::class) fun invalidGlyphPercentRejected() {
        StudioMath.extent(.3,1.0,.05,116)
    }
}
