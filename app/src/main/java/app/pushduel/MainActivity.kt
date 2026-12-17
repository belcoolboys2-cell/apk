package app.pushduel

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import app.pushduel.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { Prefs(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.nav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> show(HomeFragment())
                R.id.nav_train -> show(TrainFragment())
                R.id.nav_duels -> show(DuelsFragment())
            }
            true
        }

        if (savedInstanceState == null) {
            if (prefs.userName.isBlank() || !prefs.isFirebaseConfigured) {
                show(OnboardingFragment(), showNav = false)
            } else {
                show(HomeFragment())
            }
        }
    }

    fun enterApp() {
        binding.nav.visibility = android.view.View.VISIBLE
        binding.nav.selectedItemId = R.id.nav_home
        show(HomeFragment())
    }

    fun hideNav() {
        binding.nav.visibility = android.view.View.GONE
    }

    fun show(f: Fragment, showNav: Boolean = true) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, f)
            .commitAllowingStateLoss()
        binding.nav.visibility = if (showNav) android.view.View.VISIBLE else android.view.View.GONE
    }
}
