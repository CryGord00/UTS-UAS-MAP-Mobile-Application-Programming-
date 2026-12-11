package com.senorita.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.rememberNavController
import com.senorita.app.data.repository.SenoritaRepository
import com.senorita.app.ui.navigation.SenoritaNavGraph
import com.senorita.app.ui.theme.SENORITATheme
import com.senorita.app.ui.viewmodel.AuthViewModel
import com.senorita.app.ui.viewmodel.CartViewModel
import com.senorita.app.ui.viewmodel.MenuViewModel
import com.senorita.app.ui.viewmodel.OrderViewModel
import com.senorita.app.ui.viewmodel.ProfileViewModel
import com.senorita.app.ui.viewmodel.RewardsViewModel
import com.senorita.app.ui.viewmodel.SenoritaViewModelFactory

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = SenoritaRepository.getInstance(applicationContext)
        val factory = SenoritaViewModelFactory(repository)
        val viewModelProvider = ViewModelProvider(this, factory)

        val authViewModel = viewModelProvider[AuthViewModel::class.java]
        val menuViewModel = viewModelProvider[MenuViewModel::class.java]
        val cartViewModel = viewModelProvider[CartViewModel::class.java]
        val orderViewModel = viewModelProvider[OrderViewModel::class.java]
        val rewardsViewModel = viewModelProvider[RewardsViewModel::class.java]
        val profileViewModel = viewModelProvider[ProfileViewModel::class.java]

        setContent {
            SENORITATheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    SenoritaNavGraph(
                        navController = navController,
                        authViewModel = authViewModel,
                        menuViewModel = menuViewModel,
                        cartViewModel = cartViewModel,
                        orderViewModel = orderViewModel,
                        rewardsViewModel = rewardsViewModel,
                        profileViewModel = profileViewModel
                    )
                }
            }
        }
    }
}
