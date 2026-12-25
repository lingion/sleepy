package com.lingion.sleepy.widget

import android.content.Context
import com.lingion.sleepy.R

/** 全部渲染器与裁剪层共用的小组件外圆角 (px)。 */
internal fun widgetCornerPx(context: Context): Float =
    context.resources.getDimension(R.dimen.widget_corner_radius)
