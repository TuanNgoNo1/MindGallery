package com.example.mindgallery.ui.notes

import android.content.Context
import android.util.AttributeSet
import android.widget.EditText

/**
 * Custom EditText để lắng nghe sự kiện selection change
 */
class SelectableEditText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : EditText(context, attrs, defStyleAttr) {
    
    var onSelectionChangedListener: ((Int, Int) -> Unit)? = null
    
    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onSelectionChangedListener?.invoke(selStart, selEnd)
    }
}

