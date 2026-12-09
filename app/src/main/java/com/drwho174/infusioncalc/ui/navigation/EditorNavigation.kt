package com.drwho174.infusioncalc.ui.navigation

import androidx.navigation3.runtime.NavKey

/** После «Сохранить» редактор закрывается, а стек возвращается к каталогу. */
internal fun MutableList<NavKey>.returnToCatalogAfterEditorSave() {
    removeLastOrNull()
    while (isNotEmpty() && last() !is CatalogKey) removeLastOrNull()
    if (isEmpty()) add(CatalogKey)
}

/** После «К расчёту» старый калькулятор заменяется калькулятором сохранённого препарата. */
internal fun MutableList<NavKey>.openCalculatorAfterEditorSave(drugId: String) {
    removeLastOrNull()
    while (isNotEmpty() && last() is CalculatorKey) removeLastOrNull()
    add(CalculatorKey(drugId))
}
