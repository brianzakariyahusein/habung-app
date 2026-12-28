package id.habung.app.ui.components

import android.content.Context
import android.text.InputType
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import id.habung.app.databinding.DialogFormBinding
import id.habung.app.databinding.FormFieldCheckboxBinding
import id.habung.app.databinding.FormFieldChoiceBinding
import id.habung.app.databinding.FormFieldTextBinding

enum class FormFieldType { TEXT, CHOICE, CHECKBOX }

data class FormField(
    val key: String,
    val label: String,
    val type: FormFieldType = FormFieldType.TEXT,
    val defaultValue: String = "",
    val options: List<Pair<String, String>> = emptyList(),
    val numeric: Boolean = false,
)

/**
 * Generic form dialog component. Layouts live in dialog_form.xml and
 * form_field_*.xml; pages only declare [FormField] descriptors.
 */
object FormDialog {
    fun show(
        context: Context,
        title: String,
        fields: List<FormField>,
        submitLabel: String = "Kirim",
        onSubmit: (Map<String, String>) -> Unit,
    ) {
        val binding = DialogFormBinding.inflate(LayoutInflater.from(context))
        val inflater = LayoutInflater.from(context)
        val readers = LinkedHashMap<String, () -> String>()

        for (field in fields) {
            when (field.type) {
                FormFieldType.TEXT -> {
                    val item = FormFieldTextBinding.inflate(inflater, binding.fieldsContainer, true)
                    item.fieldLabel.text = field.label
                    item.fieldInput.hint = field.label
                    item.fieldInput.setText(field.defaultValue)
                    item.fieldInput.inputType = if (field.numeric) {
                        InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    } else {
                        InputType.TYPE_CLASS_TEXT
                    }
                    readers[field.key] = { item.fieldInput.text.toString().trim() }
                }

                FormFieldType.CHOICE -> {
                    val item = FormFieldChoiceBinding.inflate(inflater, binding.fieldsContainer, true)
                    item.fieldLabel.text = field.label
                    item.fieldSpinner.adapter = ArrayAdapter(
                        context,
                        android.R.layout.simple_spinner_item,
                        field.options.map { it.second },
                    ).also { adapter ->
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    }
                    val defaultIndex = field.options.indexOfFirst { it.first == field.defaultValue }
                    if (defaultIndex >= 0) item.fieldSpinner.setSelection(defaultIndex)
                    readers[field.key] = {
                        field.options.getOrNull(item.fieldSpinner.selectedItemPosition)?.first ?: field.defaultValue
                    }
                }

                FormFieldType.CHECKBOX -> {
                    val item = FormFieldCheckboxBinding.inflate(inflater, binding.fieldsContainer, true)
                    item.fieldCheckbox.text = field.label
                    item.fieldCheckbox.isChecked = field.defaultValue == "true"
                    readers[field.key] = { if (item.fieldCheckbox.isChecked) "true" else "false" }
                }
            }
        }

        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(binding.root)
            .setPositiveButton(submitLabel) { _, _ ->
                onSubmit(readers.mapValues { it.value() })
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
