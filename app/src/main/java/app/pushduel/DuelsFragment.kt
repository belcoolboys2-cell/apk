package app.pushduel

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import app.pushduel.databinding.FragmentDuelsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DuelsFragment : Fragment() {

    private var _b: FragmentDuelsBinding? = null
    private val b get() = _b!!
    private val repo by lazy { DuelRepository(requireContext()) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentDuelsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.btnCreate.setOnClickListener { createDuel() }
        b.btnJoin.setOnClickListener { joinDialog() }
        if (!repo.isReady()) {
            b.stateText.text = "Firebase не настроен. Открой настройки профиля и вставь конфиг проекта."
            b.stateText.visibility = View.VISIBLE
            b.btnCreate.isEnabled = false
            b.btnJoin.isEnabled = false
            return
        }
        b.stateText.visibility = View.GONE
        reload()
    }

    override fun onResume() {
        super.onResume()
        if (_b != null && repo.isReady()) reload()
    }

    private fun reload() {
        b.stateText.visibility = View.VISIBLE
        b.stateText.text = "Загрузка…"
        b.list.removeAllViews()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val duels = repo.myDuels()
                b.stateText.visibility = if (duels.isEmpty()) View.VISIBLE else View.GONE
                if (duels.isEmpty()) b.stateText.text = "Пока нет дуэлей. Создай или введи код друга!"
                duels.forEach { renderDuel(it) }
                DuelWidgetProvider.refresh(requireContext())
            } catch (e: Exception) {
                b.stateText.text = "Ошибка: ${e.message}"
            }
        }
    }

    private suspend fun renderDuel(d: Duel) {
        val loaded = try { repo.loadScores(d) } catch (e: Exception) { d }
        val me = Prefs(requireContext()).userId
        val isHost = d.hostId == me
        val friendName = if (isHost) d.guestName else d.hostName
        val my = loaded.myScore
        val fr = loaded.friendScore

        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 40, 48, 40)
            setBackgroundResource(R.drawable.card_bg)
        }
        fun text(s: String, size: Float, color: Int, bold: Boolean = false): TextView =
            TextView(requireContext()).apply {
                text = s; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

        card.addView(text("Дуэль на 7 дней · код ${d.inviteCode}", 13f, resources.getColor(R.color.text_secondary, null)))
        card.addView(LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 8)
            addView(TextView(requireContext()).apply {
                text = my.toString(); textSize = 34f; setTextColor(resources.getColor(R.color.accent2, null))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(requireContext()).apply {
                text = "  :  "; textSize = 22f; setTextColor(resources.getColor(R.color.text_secondary, null))
            })
            addView(TextView(requireContext()).apply {
                text = fr.toString(); textSize = 34f; setTextColor(resources.getColor(R.color.accent, null))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
        })
        val who = if (friendName == null) "Ждём соперника — отправь ему код!" else "Ты против $friendName"
        card.addView(text(who, 15f, resources.getColor(R.color.text_primary, null)))
        val df = SimpleDateFormat("dd.MM", Locale.getDefault())
        card.addView(
            text(
                "${df.format(d.startAt)} — ${df.format(d.endAt)} · осталось ${d.daysLeft()} дн",
                13f, resources.getColor(R.color.text_secondary, null)
            )
        )
        b.list.addView(card)
        (b.list.getChildAt(b.list.childCount - 1) as? LinearLayout)?.let {
            (it.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = 24
        }
    }

    private fun createDuel() {
        b.btnCreate.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val d = repo.createDuel()
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Дуэль создана!")
                    .setMessage("Код приглашения:\n\n${d.inviteCode}\n\nОтправь его другу — он введёт код у себя, и начнётся 7-дневная дуэль.")
                    .setPositiveButton("OK") { _, _ -> reload() }
                    .show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                b.btnCreate.isEnabled = true
            }
        }
    }

    private fun joinDialog() {
        val input = EditText(requireContext()).apply {
            hint = "Код дуэли"
            setSingleLine()
        }
        val wrap = LinearLayout(requireContext()).apply {
            setPadding(64, 32, 64, 0)
            orientation = LinearLayout.VERTICAL
            addView(input)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Вступить в дуэль")
            .setView(wrap)
            .setPositiveButton("Вступить") { _, _ ->
                val code = input.text.toString().trim()
                if (code.length < 4) {
                    Toast.makeText(requireContext(), "Введи код из сообщения друга", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        repo.joinByCode(code)
                        Toast.makeText(requireContext(), "Ты в дуэли! Погнали 7 дней 🔥", Toast.LENGTH_SHORT).show()
                        reload()
                    } catch (e: Exception) {
                        Toast.makeText(requireContext(), e.message ?: "Ошибка", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
