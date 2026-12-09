package com.senorita.app.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.senorita.app.ui.screens.auth.LoginScreen
import com.senorita.app.ui.screens.auth.AuthRequiredScreen
import com.senorita.app.ui.screens.auth.OtpVerificationScreen
import com.senorita.app.ui.screens.auth.RegisterScreen
import com.senorita.app.ui.screens.cart.CartScreen
import com.senorita.app.ui.screens.home.HomeScreen
import com.senorita.app.ui.screens.menu.MenuDetailScreen
import com.senorita.app.ui.screens.menu.MenuListScreen
import com.senorita.app.ui.screens.notification.NotificationScreen
import com.senorita.app.ui.screens.onboarding.OnboardingScreen
import com.senorita.app.ui.screens.order.*
import com.senorita.app.ui.screens.outlet.OutletLocationScreen
import com.senorita.app.ui.screens.profile.EditProfileScreen
import com.senorita.app.ui.screens.profile.ProfileScreen
import com.senorita.app.ui.screens.rewards.RewardsScreen
import com.senorita.app.ui.screens.splash.SplashScreen
import com.senorita.app.ui.viewmodel.*

@Composable
fun SenoritaNavGraph(
    navController: NavHostController,
    authViewModel: AuthViewModel,
    menuViewModel: MenuViewModel,
    cartViewModel: CartViewModel,
    orderViewModel: OrderViewModel,
    rewardsViewModel: RewardsViewModel,
    profileViewModel: ProfileViewModel
) {
    val cartItems by cartViewModel.cartItems.collectAsState()
    val navigateToHome = {
        val removedExistingHome = navController.popBackStack(Screen.Home.route, inclusive = true)
        if (removedExistingHome) {
            navController.navigate(Screen.Home.route) { launchSingleTop = true }
        } else {
            navController.navigate(Screen.Home.route) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
    val openAuthFromGate: (String) -> Unit = { route ->
        authViewModel.resetFormErrors()
        navController.navigate(route) {
            popUpTo(Screen.AuthRequired.route) { inclusive = true }
            launchSingleTop = true
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val hasDarkStatusBarBackground = currentRoute in setOf(
        Screen.Splash.route,
        Screen.Home.route,
        Screen.ScanQr.route
    )
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, orderViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                orderViewModel.refreshOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !hasDarkStatusBarBackground
            insetsController.isAppearanceLightNavigationBars = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
            SenoritaBottomBar(
                navController = navController,
                cartItemCount = cartItems.sumOf { it.quantity },
                isGuest = authViewModel.isGuest
            )
        }
    ) { innerPadding ->
        val bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
        NavHost(
            navController = navController,
            startDestination = Screen.Splash.route,
            modifier = Modifier
                .padding(bottomPadding)
                .consumeWindowInsets(bottomPadding)
        ) {
            composable(Screen.Splash.route) {
                SplashScreen(
                    checkSession = { authViewModel.checkExistingSession() },
                    onNavigateNext = { isLoggedIn ->
                        if (isLoggedIn) {
                            profileViewModel.refreshProfile()
                            rewardsViewModel.refreshPoints()
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Splash.route) { inclusive = true }
                            }
                        } else {
                            navController.navigate(Screen.Onboarding.route) {
                                popUpTo(Screen.Splash.route) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(Screen.Onboarding.route) {
                OnboardingScreen(
                    onNavigateToLogin = {
                        authViewModel.resetFormErrors()
                        navController.navigate(Screen.Login.route)
                    },
                    onNavigateToRegister = {
                        authViewModel.resetFormErrors()
                        navController.navigate(Screen.Register.route)
                    }
                )
            }

            composable(Screen.Login.route) {
                LoginScreen(
                    authViewModel = authViewModel,
                    onLoginSuccess = {
                        authViewModel.isGuest = false
                        profileViewModel.refreshProfile()
                        rewardsViewModel.refreshPoints()
                        navigateToHome()
                    },
                    onNavigateToRegister = {
                        authViewModel.resetFormErrors()
                        navController.navigate(Screen.Register.route)
                    },
                    onNeedsEmailVerification = {
                        navController.navigate(Screen.Otp.route)
                    },
                    onContinueAsGuest = {
                        authViewModel.isGuest = true
                        authViewModel.resetFormErrors()
                        navigateToHome()
                    }
                )
            }

            composable(Screen.Register.route) {
                RegisterScreen(
                    authViewModel = authViewModel,
                    onRegisterSuccess = {
                        authViewModel.isGuest = false
                        profileViewModel.refreshProfile()
                        rewardsViewModel.refreshPoints()
                        navController.navigate(Screen.Otp.route)
                    },
                    onNavigateToOtp = { navController.navigate(Screen.Otp.route) },
                    onNavigateToLogin = {
                        authViewModel.resetFormErrors()
                        navController.navigate(Screen.Login.route)
                    }
                )
            }

            composable(Screen.Otp.route) {
                OtpVerificationScreen(
                    authViewModel = authViewModel,
                    onOtpSuccess = {
                        authViewModel.isGuest = false
                        profileViewModel.refreshProfile()
                        rewardsViewModel.refreshPoints()
                        navigateToHome()
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Screen.AuthRequired.route) {
                AuthRequiredScreen(
                    onBackClick = { navController.popBackStack() },
                    onLoginClick = { openAuthFromGate(Screen.Login.route) },
                    onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                )
            }

            composable(Screen.Home.route) {
                HomeScreen(
                    menuViewModel = menuViewModel,
                    profileViewModel = profileViewModel,
                    orderViewModel = orderViewModel,
                    isGuest = authViewModel.isGuest,
                    onNavigateToMenu = { navController.navigate(Screen.MenuList.route) },
                    onNavigateToDetail = { itemId ->
                        navController.navigate(Screen.MenuDetail.createRoute(itemId))
                    },
                    onNavigateToOutletLocation = { navController.navigate(Screen.OutletLocation.route) },
                    onNavigateToRewards = { navController.navigate(Screen.Rewards.route) },
                    onNavigateToNotifications = { navController.navigate(Screen.Notification.route) }
                )
            }

            composable(Screen.MenuList.route) {
                MenuListScreen(
                    menuViewModel = menuViewModel,
                    onNavigateToDetail = { itemId ->
                        navController.navigate(Screen.MenuDetail.createRoute(itemId))
                    }
                )
            }

            composable(
                route = Screen.MenuDetail.route,
                arguments = listOf(navArgument("itemId") { type = NavType.StringType })
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId") ?: ""
                MenuDetailScreen(
                    itemId = itemId,
                    menuViewModel = menuViewModel,
                    isGuest = authViewModel.isGuest,
                    onBackClick = { navController.popBackStack() },
                    onAddToCartSuccess = {
                        val returnedToMenu = navController.popBackStack(
                            Screen.MenuList.route,
                            inclusive = false
                        )
                        if (!returnedToMenu) {
                            navController.navigate(Screen.MenuList.route) {
                                popUpTo(Screen.Home.route) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    },
                    onRequireLogin = {
                        navController.navigate(Screen.AuthRequired.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.Cart.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else {
                    CartScreen(
                        cartViewModel = cartViewModel,
                        onNavigateToChooseOutlet = { navController.navigate(Screen.ChooseOutlet.route) },
                        onNavigateToMenu = { navController.navigate(Screen.MenuList.route) }
                    )
                }
            }

            composable(Screen.ChooseOutlet.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else {
                    ChooseOutletScreen(
                        orderViewModel = orderViewModel,
                        onBackClick = { navController.popBackStack() },
                        onNavigateToScanQr = { navController.navigate(Screen.ScanQr.route) },
                        onNavigateToPayment = { navController.navigate(Screen.Payment.route) }
                    )
                }
            }

            composable(Screen.ScanQr.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else {
                    ScanQrScreen(
                        orderViewModel = orderViewModel,
                        onBackClick = { navController.popBackStack() },
                        onScanComplete = {
                            navController.popBackStack()
                            navController.navigate(Screen.Payment.route)
                        }
                    )
                }
            }

            composable(Screen.Payment.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else {
                    PaymentScreen(
                        cartViewModel = cartViewModel,
                        orderViewModel = orderViewModel,
                        onBackClick = { navController.popBackStack() },
                        onPaymentSuccess = { newOrderId ->
                            navController.navigate(Screen.OrderTracking.createRoute(newOrderId)) {
                                popUpTo(Screen.Home.route) { inclusive = false }
                            }
                        }
                    )
                }
            }

            composable(
                route = Screen.OrderTracking.route,
                arguments = listOf(navArgument("orderId") { type = NavType.StringType })
            ) { backStackEntry ->
                val orderId = backStackEntry.arguments?.getString("orderId") ?: ""
                OrderTrackingScreen(
                    orderId = orderId,
                    orderViewModel = orderViewModel,
                    onBackClick = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    },
                    onNavigateToHome = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    },
                    onNavigateToReceipt = { id ->
                        navController.navigate(Screen.OnlineReceipt.createRoute(id))
                    }
                )
            }

            composable(
                route = Screen.OnlineReceipt.route,
                arguments = listOf(navArgument("orderId") { type = NavType.StringType })
            ) { backStackEntry ->
                val orderId = backStackEntry.arguments?.getString("orderId") ?: ""
                OnlineReceiptScreen(
                    orderId = orderId,
                    orderViewModel = orderViewModel,
                    onBackClick = { navController.popBackStack() },
                    onNavigateToHome = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.OrderHistory.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else {
                    OrderHistoryScreen(
                        orderViewModel = orderViewModel,
                        onBackClick = { navController.popBackStack() },
                        onNavigateToTracking = { id -> navController.navigate(Screen.OrderTracking.createRoute(id)) },
                        onNavigateToReceipt = { id -> navController.navigate(Screen.OnlineReceipt.createRoute(id)) }
                    )
                }
            }

            composable(Screen.Rewards.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else {
                    RewardsScreen(
                        rewardsViewModel = rewardsViewModel,
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            composable(Screen.OutletLocation.route) {
                val outlets by orderViewModel.outlets.collectAsState()
                OutletLocationScreen(
                    outlets = outlets,
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Screen.Profile.route) {
                if (authViewModel.isGuest) {
                    AuthRequiredScreen(
                        onBackClick = { navController.popBackStack() },
                        onLoginClick = { openAuthFromGate(Screen.Login.route) },
                        onRegisterClick = { openAuthFromGate(Screen.Register.route) }
                    )
                } else ProfileScreen(
                    profileViewModel = profileViewModel,
                    onNavigateToEditProfile = { navController.navigate(Screen.EditProfile.route) },
                    onNavigateToOrders = { navController.navigate(Screen.OrderHistory.route) },
                    onNavigateToRewards = { navController.navigate(Screen.Rewards.route) },
                    onNavigateToOutletLocation = { navController.navigate(Screen.OutletLocation.route) },
                    onLogoutSuccess = {
                        authViewModel.isGuest = false
                        authViewModel.resetFormErrors()
                        rewardsViewModel.refreshPoints()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.EditProfile.route) {
                EditProfileScreen(
                    profileViewModel = profileViewModel,
                    onBackClick = { navController.popBackStack() },
                    onSaveSuccess = { navController.popBackStack() }
                )
            }

            composable(Screen.Notification.route) {
                NotificationScreen(
                    orderViewModel = orderViewModel,
                    onBackClick = { navController.popBackStack() }
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
