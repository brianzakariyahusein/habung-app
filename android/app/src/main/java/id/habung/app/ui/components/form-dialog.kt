package id.habung.app.ui.components

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import id.habung.app.R
import java.util.LinkedHashMap

enum class FormFieldType { TEXT, CHOICE, CHECKBOX }

data class FormField(
    val key: String,
    val label: String,
    val type: FormFieldType = FormFieldType.TEXT,
    val defaultValue: String = "",
    val options: List<Pair<String, String>> = emptyList(),
    val numeric: Boolean = false,
)

object FormDialog {
    fun show(
        context: Context,
        title: String,
        fields: List<FormField>,
        submitLabel: String = "Kirim",
        onSubmit: (Map<String, String>) -> Unit,
    ) {
        val inflater = LayoutInflater.from(context)
        val root = inflater.inflate(R.layout.dialog_form, null)
        val container = root.findViewById<LinearLayout>(R.id.form_fields_container)
        val readers = LinkedHashMap<String, () -> String>()

        for (field in fields) {
            when (field.type) {
                FormFieldType.TEXT -> {
                    val row = inflater.inflate(R.layout.view_form_text, container, false)
                    row.findViewById<TextView>(R.id.form_label).text = field.label
                    val edit = row.findViewById<EditText>(R.id.form_edit).apply {
                        hint = field.label
                        setText(field.defaultValue)
                        inputType = if (field.numeric) {
                            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                        } else {
                            InputType.TYPE_CLASS_TEXT
                        }
                    }
                    container.addView(row)
                    readers[field.key] = { edit.text.toString().trim() }
                }
                FormFieldType.CHOICE -> {
                    val row = inflater.inflate(R.layout.view_form_choice, container, false)
                    row.findViewById<TextView>(R.id.form_label).text = field.label
                    val spinner = row.findViewById<Spinner>(R.id.form_spinner).apply {
                        adapter = ArrayAdapter(
                            context,
                            android.R.layout.simple_spinner_item,
                            field.options.map { it.second },
                        ).also { adapter ->
                            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        }
                    }
                    val defaultIndex = field.options.indexOfFirst { it.first == field.defaultValue }
                    if (defaultIndex >= 0) spinner.setSelection(defaultIndex)
                    container.addView(row)
                    readers[field.key] = {
                        field.options.getOrNull(spinner.selectedItemPosition)?.first ?: field.defaultValue
                    }
                }
                FormFieldType.CHECKBOX -> {
                    val row = inflater.inflate(R.layout.view_form_checkbox, container, false)
                    val checkBox = row.findViewById<CheckBox>(R.id.form_checkbox).apply {
                        text = field.label
                        isChecked = field.defaultValue == "true"
                    }
                    container.addView(row)
                    readers[field.key] = { if (checkBox.isChecked) "true" else "false" }
                }
            }
        }

        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(root)
            .setPositiveButton(submitLabel) { _, _ ->
                onSubmit(readers.mapValues { it.value() })
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
