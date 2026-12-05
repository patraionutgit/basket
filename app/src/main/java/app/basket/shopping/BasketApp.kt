package app.basket.shopping

import android.app.Application
import android.content.Context
import app.basket.shopping.data.ShoppingStore

class BasketApp : Application() {

    lateinit var store: ShoppingStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = ShoppingStore(this)
    }
}

val Context.store: ShoppingStore get() = (applicationContext as BasketApp).store
