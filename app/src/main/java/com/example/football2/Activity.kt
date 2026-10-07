package com.example.football2

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class Activity : AppCompatActivity() {

    private var rewardedAd: RewardedAd? = null
    //    private val REWARDED_AD_ID = "ca-app-pub-1895204889916566/5386262387"
    private val REWARDED_AD_ID = "ca-app-pub-3940256099942544/5224354917"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_)

        MobileAds.initialize(this) { initializationStatus ->
            Log.d("AdMob", "تمت تهيئة SDK بنجاح")
            loadRewardedAd()
        }
        val btnPlay = findViewById<Button>(R.id.btnPlay)
        val btnStatistics = findViewById<Button>(R.id.btnStatistics)
        val btnSettings = findViewById<Button>(R.id.btnSettings)
        val btnAbout = findViewById<Button>(R.id.btnAbout)

        // الانتقال إلى شاشة اللعب عند الضغط على Play
        btnPlay.setOnClickListener {
            // يمكنك تمرير LEVEL_ID و LOGO_ID افتراضي أو نقله لشاشة اختيار المستويات
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
        }

        btnStatistics.setOnClickListener {
            // أضف شاشة الإحصائيات هنا لاحقاً
            val intent = Intent(this, StaticsActivity::class.java)
            startActivity(intent)
        }

        btnSettings.setOnClickListener {
            // أضف شاشة الإعدادات هنا لاحقاً
            val intent = Intent(this, SettingsActivity::class.java)
            startActivity(intent)
        }

        btnAbout.setOnClickListener {
            // أضف شاشة حول التطبيق هنا لاحقاً
        }
    }
    private fun loadRewardedAd() {
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            this,
            REWARDED_AD_ID,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    rewardedAd = null
                    Log.e("AdMob", "فشل تحميل الإعلان: ${adError.message} | Code: ${adError.code}")
                }

                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    Log.d("AdMob", "تم تحميل الإعلان بنجاح وهو جاهز للعرض")
                }
            }
        )
    }
}