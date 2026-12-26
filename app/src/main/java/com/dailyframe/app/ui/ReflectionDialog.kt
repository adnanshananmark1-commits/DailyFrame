package com.dailyframe.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.widget.Toast
import androidx.core.view.isVisible
import com.dailyframe.app.R
import com.dailyframe.app.data.ReflectionEntry
import com.dailyframe.app.data.ReflectionRepository
import com.dailyframe.app.databinding.DialogReflectionBinding

object ReflectionDialog {
    fun show(
        context: Context,
        profileId: String,
        dateKey: String,
        existing: ReflectionEntry? = null,
        startInEditor: Boolean = existing != null,
        onSaved: () -> Unit = {}
    ) {
        val repo = ReflectionRepository(context)
        val question = existing?.question ?: repo.pickQuestionForToday()

        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val b = DialogReflectionBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(b.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (context.resources.displayMetrics.widthPixels * 0.92).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        b.tvReflectionQuestion.text = question

        fun openEditor() {
            b.reflectionPromptActions.isVisible = false
            b.reflectionInputSection.isVisible = true
            b.etReflectionAnswer.requestFocus()
        }

        if (existing != null) {
            b.etReflectionAnswer.setText(existing.answer)
            b.etReflectionAnswer.setSelection(existing.answer.length)
        }
        b.tvReflectionCounter.text = "${b.etReflectionAnswer.text?.length ?: 0} / ${ReflectionRepository.MAX_LENGTH}"

        if (startInEditor) {
            openEditor()
        } else {
            b.reflectionPromptActions.isVisible = true
            b.reflectionInputSection.isVisible = false
        }

        b.etReflectionAnswer.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val len = s?.length ?: 0
                b.tvReflectionCounter.text = "$len / ${ReflectionRepository.MAX_LENGTH}"
            }
        })

        b.btnReflectionSkip.setOnClickListener { dialog.dismiss() }
        b.btnReflectionCancel.setOnClickListener { dialog.dismiss() }
        b.btnReflectionAnswer.setOnClickListener { openEditor() }
        b.btnReflectionSave.setOnClickListener {
            val answer = b.etReflectionAnswer.text?.toString()?.trim().orEmpty()
            if (answer.isNotEmpty()) {
                repo.save(profileId, dateKey, question, answer)
                Toast.makeText(context, R.string.reflection_saved, Toast.LENGTH_SHORT).show()
                onSaved()
            }
            dialog.dismiss()
        }

        dialog.show()
    }
}
