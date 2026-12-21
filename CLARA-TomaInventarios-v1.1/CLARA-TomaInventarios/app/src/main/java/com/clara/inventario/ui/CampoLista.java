package com.clara.inventario.ui;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;

/**
 * Campo de lista: al tocarlo se despliega TODA la lista de inmediato y se abre el teclado
 * para filtrar si se desea. Mientras se escribe, la lista se reduce a las coincidencias.
 */
public class CampoLista extends MaterialAutoCompleteTextView {

    public CampoLista(Context context) {
        super(context);
    }

    public CampoLista(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public CampoLista(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    /** Permite mostrar la lista aunque el campo esté vacío. */
    @Override
    public boolean enoughToFilter() {
        return true;
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect);
        if (focused) desplegar();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean r = super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_UP && isEnabled()) {
            if (!isPopupShowing()) desplegar();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        }
        return r;
    }

    /** Filtra con el texto actual (vacío = toda la lista) y muestra la lista. */
    public void desplegar() {
        if (getAdapter() == null || getWindowToken() == null) return;
        post(() -> {
            if (getWindowToken() == null) return;
            performFiltering(getText(), 0);
            showDropDown();
        });
    }
}
