package it.tabletmonitor

import android.view.MotionEvent
import android.view.View
import java.nio.ByteBuffer

/** Fingers on the image → Touch messages with coordinates from 0 to 1. */
class TouchSender(private val send: (ByteArray) -> Unit) : View.OnTouchListener {
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        fun pointer(index: Int, state: Int) = send(
            ByteBuffer.allocate(10)
                .put(event.getPointerId(index).toByte())
                .put(state.toByte())
                .putFloat((event.getX(index) / view.width).coerceIn(0f, 1f))
                .putFloat((event.getY(index) / view.height).coerceIn(0f, 1f))
                .array()
        )
        // moves at once instead of one group per frame of the screen
        if (event.actionMasked == MotionEvent.ACTION_DOWN) view.requestUnbufferedDispatch(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> pointer(event.actionIndex, 0)
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) pointer(i, 1)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointer(event.actionIndex, 2)
            MotionEvent.ACTION_CANCEL -> pointer(event.actionIndex, 3)
        }
        return true
    }
}
