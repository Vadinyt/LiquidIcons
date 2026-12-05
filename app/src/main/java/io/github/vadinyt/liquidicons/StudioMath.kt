package io.github.vadinyt.liquidicons

import kotlin.math.pow

/** Bounded optical scale and centroid correction in normalized canvas units. */
internal object StudioMath {
    fun extent(density:Double, aspect:Double, relativeStroke:Double, glyphPercent:Int):Double {
        require(density.isFinite() && density in 0.0..1.0)
        require(aspect.isFinite() && aspect > 0.0 && aspect <= 1.0)
        require(relativeStroke.isFinite() && relativeStroke >= 0.0)
        require(glyphPercent in 70..115)
        var v=.582*(density.coerceAtLeast(.12)/.42).pow(-.16)
        if(relativeStroke<.035 && density<.48)v*=1.035
        if(aspect<.55)v*=1.045
        return (v.coerceIn(.535,.64)*glyphPercent/100).coerceAtMost(.72)
    }
    fun shift(center:Double, centroid:Double, scale:Float):Float =
        ((center-centroid)*scale*.33).coerceIn(-9.2,9.2).toFloat()
}
