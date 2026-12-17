package app.pushduel

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import app.pushduel.databinding.FragmentHomeBinding
import kotlinx.coroutines.launch
import java.util.Date

class HomeFragment : Fragment() {

    private var _b: FragmentHomeBinding? = null
    private val b get() = _b!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentHomeBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val prefs = Prefs(requireContext())
        b.greeting.text = "Привет, ${prefs.userName.ifBlank { "игрок" }}!"
        renderToday()

        b.btnTrain.setOnClickListener { (activity as? MainActivity)?.show(TrainFragment()) }
        b.btnDuels.setOnClickListener { (activity as? MainActivity)?.show(DuelsFragment()) }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val repo = DuelRepository(requireContext())
                if (!repo.isReady()) return@launch
                val duels = repo.myDuels().filter { it.myTotal() }
                if (duels.isEmpty()) {
                    b.duelsCard.visibility = View.VISIBLE
                    b.duelsHint.text = "Активных дуэлей нет — кинь вызов другу!"
                    return@launch
                }
                b.duelsCard.visibility = View.VISIBLE
                b.duelsList.removeAllViews()
                duels.forEach { d ->
                    val loaded = repo.loadScores(d)
                    val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
                    val title = TextView(requireContext()).apply {
                        text = "Ты $loaded.myScore : ${loaded.friendScore} ${friendNameOf(loaded)} · ${loaded.daysLeft()} дн"
                        textSize = 15f
                        setTextColor(resources.getColor(R.color.text_primary, null))
                    }
                    row.addView(title)
                    b.duelsList.addView(row)
                }
            } catch (e: Exception) {
                b.duelsCard.visibility = View.VISIBLE
                b.duelsHint.text = "Не удалось загрузить дуэли: ${e.message}"
            }
        }
    }

    private fun friendNameOf(d: Duel): String {
        val me = Prefs(requireContext()).userId
        return if (d.hostId == me) d.guestName ?: "Друг" else d.hostName
    }

    private fun renderToday() {
        val count = ScoreStore.currentToday(requireContext())
        b.todayCount.text = count.toString()
        b.todayLabel.text = if (count == 1) "отжимание сегодня" else "отжиманий сегодня"
        b.syncState.text =
            if (Prefs(requireContext()).isFirebaseConfigured) "Синхронизация включена"
            else "Firebase не настроен — дуэли недоступны"
    }

    override fun onResume() {
        super.onResume()
        if (_b != null) renderToday()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
