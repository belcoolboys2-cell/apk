package app.pushduel

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import app.pushduel.databinding.FragmentOnboardingBinding

class OnboardingFragment : Fragment() {

    private var _b: FragmentOnboardingBinding? = null
    private val b get() = _b!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentOnboardingBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        (activity as? MainActivity)?.hideNav()
        b.btnStart.setOnClickListener {
            val name = b.nameInput.text.toString().trim()
            if (name.length < 2) {
                b.nameLayout.error = "Введи имя (минимум 2 символа)"
                return@setOnClickListener
            }
            val prefs = Prefs(requireContext())
            if (!prefs.applyFirebaseJson(b.fbConfigInput.text.toString())) {
                b.fbConfigLayout.error = "Не удалось разобрать JSON. Скопируй объект целиком из консоли Firebase."
                return@setOnClickListener
            }
            prefs.userName = name
            Toast.makeText(requireContext(), "Готово! Firebase подключён", Toast.LENGTH_SHORT).show()
            (activity as? MainActivity)?.enterApp()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
