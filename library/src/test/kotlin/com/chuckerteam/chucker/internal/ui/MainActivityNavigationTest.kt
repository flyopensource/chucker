package com.chuckerteam.chucker.internal.ui

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.appcompat.app.ActionBar
import androidx.appcompat.widget.Toolbar
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.api.Chucker
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAppTask

@RunWith(RobolectricTestRunner::class)
internal class MainActivityNavigationTest {
    @Test
    fun `toolbar back restores existing app task`() {
        withActivity { activity ->
            val task = ShadowAppTask.newInstance()
            shadowOf(task).setTaskInfo(
                ActivityManager.RecentTaskInfo().apply {
                    baseIntent = Intent().setComponent(ComponentName(activity.packageName, "example.AppActivity"))
                },
            )
            val manager = activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            shadowOf(manager).setAppTasks(listOf(task))
            assertThat(activity.supportActionBar!!.displayOptions and ActionBar.DISPLAY_HOME_AS_UP).isNotEqualTo(0)
            activity.findViewById<Toolbar>(R.id.toolbar).navigationIcon!!.let {
                // Perform the actual toolbar navigation click.
                val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
                for (index in 0 until toolbar.childCount) {
                    val view = toolbar.getChildAt(index)
                    if (view is android.widget.ImageButton) view.performClick()
                }
            }
            assertThat(shadowOf(task).hasMovedToFront()).isTrue()
            assertThat(activity.isFinishing).isTrue()
            assertThat(shadowOf(activity).nextStartedActivity).isNull()
        }
    }

    @Test
    fun `system back opens app launcher when app task is gone`() {
        withActivity { activity ->
            val launcher = ComponentName(activity.packageName, "example.AppActivity")
            shadowOf(activity.packageManager).apply {
                addActivityIfNotPresent(launcher)
                addIntentFilterForActivity(
                    launcher,
                    IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
                )
            }
            activity.onBackPressedDispatcher.onBackPressed()
            assertThat(shadowOf(activity).nextStartedActivity.component).isEqualTo(launcher)
            assertThat(activity.isFinishing).isTrue()
        }
    }

    private fun withActivity(block: (MainActivity) -> Unit) {
        val notifications = Chucker.showNotifications
        Chucker.showNotifications = false
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            block(controller.get())
        } finally {
            controller.pause().stop().destroy()
            Chucker.showNotifications = notifications
        }
    }
}
