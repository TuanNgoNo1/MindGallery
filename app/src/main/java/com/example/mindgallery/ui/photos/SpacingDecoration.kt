package com.example.mindgallery.ui.photos

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView

class SpacingDecoration(private val space: Int) : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(outRect: Rect, v: View, parent: RecyclerView, state: RecyclerView.State) {
        // Spacing đều 4 phía để tạo khoảng cách giữa các items
        outRect.set(space, space, space, space)
    }
}