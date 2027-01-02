package com.example.football2



import android.content.Context

import android.content.Intent

import android.content.SharedPreferences

import android.graphics.Color

import android.net.Uri

import android.os.Build

import android.os.Bundle

import android.os.VibrationEffect

import android.os.Vibrator

import android.os.VibratorManager

import android.util.Log

import android.view.View

import android.widget.Button

import android.widget.TextView

import android.widget.Toast

import androidx.appcompat.app.AlertDialog

import androidx.appcompat.app.AppCompatActivity

import androidx.lifecycle.ViewModelProvider

import androidx.lifecycle.lifecycleScope

import com.example.football2.db.AppDatabase

import com.example.football2.repository.GameControlRepository

import com.example.football2.repository.HintRepository

import com.example.football2.repository.LogoHintRepository

import com.example.football2.repository.LogoRepository
import com.example.football2.repository.ScoreRepository

import com.example.football2.viewModels.LogoHintViewModel

import com.example.football2.viewModels.LogoViewModel

import com.example.football2.viewModels.ViewModelFactory
import com.google.android.gms.ads.AdError

import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback

import com.google.android.gms.ads.LoadAdError

import com.google.android.gms.ads.MobileAds

import com.google.android.gms.ads.rewarded.RewardedAd

import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

import kotlinx.coroutines.launch



class SettingsActivity : AppCompatActivity() {



    private lateinit var prefs: SharedPreferences

    private lateinit var btnSound: Button

    private lateinit var btnVibration: Button

    private lateinit var logoHintViewModel: LogoHintViewModel



    private lateinit var logoViewModel: LogoViewModel



    private var currentDisplayedScore = 0





    private var isSoundOn = true

    private var isVibrationOn = true









    private lateinit var btnWatchAdScore: Button

    private lateinit var btnWatchAdHint: Button







// إعلانات Google


    private var rewardedAd: RewardedAd? = null
    private var scoreAdWatchCount = 0
    private var hintAdWatchCount = 0
    private val requiredAdsToReward = 2

// private val REWARDED_AD_ID = "ca-app-pub-1895204889916566/5386262387"

    private val REWARDED_AD_ID = "ca-app-pub-3940256099942544/5224354917"



    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_settings)





        prefs = getSharedPreferences("game_settings", Context.MODE_PRIVATE)



        val database = AppDatabase.getDatabase(this)



// 1. إنشاء كافة الـ Repositories المطلوبة

        val logoRepo = LogoRepository(database.logoDao(),database.scoreDao())

        val hintRepo = HintRepository(database.hintDao()) // 👈 تم إضافة هذا
        val scoreRepo = ScoreRepository(database.scoreDao()) // 👈 1. تأكد من إنشائه هنا
        val logoHintRepo = LogoHintRepository(database.logoHintDao())

        val gameControlRepo = GameControlRepository(

            database.gameControlDao(),

            database.logoDao(),

            database.levelDao(),

            database.hintDao(),

            database.logoHintDao(),
            database.scoreDao(),

        )



// 2. تمرير hintRepository إلى الـ Factory

        val factory = ViewModelFactory(

            logoRepository = logoRepo,

            hintRepository = hintRepo, // 👈 تم التمرير هنا

            logoHintRepository = logoHintRepo,

            gameControlRepository = gameControlRepo,

            scoreRepository = scoreRepo // 👈 أضف هذا السطر هنا لتجنب الانهيار نهائياً

        )



        logoHintViewModel = ViewModelProvider(this, factory)[LogoHintViewModel::class.java]

        logoViewModel = ViewModelProvider(this, factory)[LogoViewModel::class.java]



        setupToolbar()

        updateHeaderCounter()

        initViews()

        loadSettings()

        setupClickListeners()

        loadRewardedAd()

        setupScoreObserver()

        // 🔴 2. تحديث العداد لأول مرة فور فتح الشاشة
        updateHeaderCounter()

    }

///
private fun setupScoreObserver() {
    logoHintViewModel.scoreAnimationEvent.observe(this) { (fromValue, toValue) ->
        val toolbarView = findViewById<View>(R.id.toolbar)
        val tvCounterValue = toolbarView?.findViewById<TextView>(R.id.scoreValue)
            ?: findViewById(R.id.scoreValue)

        if (tvCounterValue != null) {
            animateScoreCounter(
                textView = tvCounterValue,
                fromValue = fromValue,
                toValue = toValue
            )
            currentDisplayedScore = toValue
        }
    }}
    ////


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

    private fun showRewardedAd(isForScore: Boolean) {
        val adToShow = rewardedAd
        if (adToShow == null) {
            Toast.makeText(this, "الإعلان يتجهز حالياً، حاول مجدداً بعد لحظات", Toast.LENGTH_SHORT).show()
            return
        }

        // تصفير المرجع فوراً حتى لا يُعاد استخدام الإعلان المستهلك
        rewardedAd = null

        var rewardEarned = false

        adToShow.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                Log.d("AdMob", "بدأ عرض الإعلان")
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.e("AdMob", "فشل عرض الإعلان: ${adError.message} | Code: ${adError.code}")
                Toast.makeText(this@SettingsActivity, "تعذر عرض الإعلان، حاول مجدداً", Toast.LENGTH_SHORT).show()
                loadRewardedAd()
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d("AdMob", "تم إغلاق الإعلان")
                if (!rewardEarned) {
                    val currentCount = if (isForScore) scoreAdWatchCount else hintAdWatchCount
                    Toast.makeText(
                        this@SettingsActivity,
                        "لم تكتمل المشاهدة (التقدم الحالي: $currentCount/$requiredAdsToReward)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                loadRewardedAd()
            }
        }

        adToShow.show(this) { _ ->
            rewardEarned = true

            if (isForScore) {
                scoreAdWatchCount++
                if (scoreAdWatchCount >= requiredAdsToReward) {
                    scoreAdWatchCount = 0
                    val scoreReward = 10
                    logoHintViewModel.addAdScoreReward(scoreReward) {
                        updateHeaderCounter()
                    }
                    Toast.makeText(this, "مبروك! حصلت على $scoreReward نقاط 🎉", Toast.LENGTH_SHORT).show()
                } else {
                    val remaining = requiredAdsToReward - scoreAdWatchCount
                    Toast.makeText(
                        this,
                        "تمت المشاهدة ($scoreAdWatchCount/$requiredAdsToReward). شاهد $remaining إعلان إضافي للنقاط",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                hintAdWatchCount++
                if (hintAdWatchCount >= requiredAdsToReward) {
                    hintAdWatchCount = 0
                    val hintReward = 2
                    logoViewModel.addAdHintReward(hintReward) {
                        updateHeaderCounter()
                    }
                    Toast.makeText(this, "مبروك! حصلت على $hintReward مساعدات 🎉", Toast.LENGTH_SHORT).show()
                } else {
                    val remaining = requiredAdsToReward - hintAdWatchCount
                    Toast.makeText(
                        this,
                        "تمت المشاهدة ($hintAdWatchCount/$requiredAdsToReward). شاهد $remaining إعلان إضافي للمساعدات",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun updateHeaderCounter() {

        lifecycleScope.launch {

//            val totalScore = logoViewModel.getTotalScore()
            val totalScore = logoHintViewModel.getTotalScore()



// 1. العثور على الـ Toolbar المضمن

            val toolbarView = findViewById<View>(R.id.toolbar)



// 2. الوصول لـ TextView الخاص بـ SCORE والمعرّفات الصحيحة من toolbar_common

            val tvCounterValue = toolbarView?.findViewById<TextView>(R.id.scoreValue)

                ?: findViewById(R.id.scoreValue)

            val tvCounterLabel = toolbarView?.findViewById<TextView>(R.id.tvToolbarTitle)

                ?: findViewById(R.id.tvToolbarTitle)


//
// 3. تحديث النص والألوان

            tvCounterLabel?.text = "SCORE"

            tvCounterLabel?.setTextColor(Color.parseColor("#FF4D4D"))



            if (tvCounterValue != null) {

                tvCounterValue.setTextColor(Color.parseColor("#FF4D4D"))



// 4. تطبيق الأنيمايشن مع تحديث القيمة

                animateScoreCounter(

                    textView = tvCounterValue,

                    fromValue = currentDisplayedScore,

                    toValue = totalScore

                )

                currentDisplayedScore = totalScore

            }

        }

    }



    private fun animateScoreCounter(textView: TextView, fromValue: Int, toValue: Int) {

        if (fromValue == toValue) {

            textView.text = String.format(java.util.Locale.ENGLISH, "%03d", toValue)

            return

        }



        val animator = android.animation.ValueAnimator.ofInt(fromValue, toValue).apply {

            duration = 800 // مدة الحركة بالملي ثانية (0.8 ثانية)

            addUpdateListener { animation ->

                val animatedValue = animation.animatedValue as Int

                textView.text = String.format(java.util.Locale.ENGLISH, "%03d", animatedValue)

            }

        }

        animator.start()

    }





    private fun setupToolbar() {

// 1. الوصول لـ XML التولبار المُضمن أولاً أو البحث مباشرة في الشاشة

        val toolbarView = findViewById<View>(R.id.toolbar)



// 2. ضبط العنوان

        val tvTitle = toolbarView?.findViewById<TextView>(R.id.title)

            ?: findViewById(R.id.title)

        tvTitle?.text = "SETTING" // أو "LEVELS" حسب الحاجة



// 3. ضبط زر الرجوع

        val btnBack = toolbarView?.findViewById<View>(R.id.back1)

            ?: findViewById(R.id.back1)

        btnBack?.setOnClickListener {

            finish()

        }

    }



    private fun initViews() {

        btnSound = findViewById(R.id.btnSound)

        btnVibration = findViewById(R.id.btnVibration)

        btnWatchAdScore = findViewById(R.id.btnWatchAdScore)

        btnWatchAdHint = findViewById(R.id.btnWatchAdHint)



// findViewById<Button>(R.id.btnBack).setOnClickListener {

// finish()

// }

    }



    private fun loadSettings() {

        isSoundOn = prefs.getBoolean("sound_effects", true)

        isVibrationOn = prefs.getBoolean("vibration", true)



        updateSoundButtonText()

        updateVibrationButtonText()

    }



    private fun setupClickListeners() {

        btnSound.setOnClickListener {

            isSoundOn = !isSoundOn

            prefs.edit().putBoolean("sound_effects", isSoundOn).apply()

            updateSoundButtonText()

        }



        btnVibration.setOnClickListener {

            isVibrationOn = !isVibrationOn

            prefs.edit().putBoolean("vibration", isVibrationOn).apply()

            updateVibrationButtonText()

            if (isVibrationOn) triggerVibration()

        }



// 🟡 إعلان زيادة النقاط (Score +50)

        btnWatchAdScore.setOnClickListener {

            showRewardedAd(isForScore = true)

        }



// 🔵 إعلان زيادة المساعدات (Hint +1)

        btnWatchAdHint.setOnClickListener {

            showRewardedAd(isForScore = false)

        }



        findViewById<Button>(R.id.btnRate).setOnClickListener {

            try {

                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))

            } catch (e: Exception) {

                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")))

            }

        }



        findViewById<Button>(R.id.btnShare).setOnClickListener {

            val shareIntent = Intent(Intent.ACTION_SEND).apply {

                type = "text/plain"

                putExtra(Intent.EXTRA_SUBJECT, "Football Logo Quiz")

                putExtra(Intent.EXTRA_TEXT, "جرب هذه اللعبة الممتعة وخمن شعارات الأندية: https://play.google.com/store/apps/details?id=$packageName")

            }

            startActivity(Intent.createChooser(shareIntent, "مشاركة عبر"))

        }



        findViewById<Button>(R.id.btnCheckUpdates).setOnClickListener {

            Toast.makeText(this, "أنت تستخدم أحدث إصدار من اللعبة", Toast.LENGTH_SHORT).show()

        }



        findViewById<Button>(R.id.btnResetGame).setOnClickListener {

            showResetConfirmationDialog()

        }

    }



    private fun updateSoundButtonText() {

        btnSound.text = if (isSoundOn) "SOUND EFFECTS ON" else "SOUND EFFECTS OFF"

    }



    private fun updateVibrationButtonText() {

        btnVibration.text = if (isVibrationOn) "VIBRATION ON" else "VIBRATION OFF"

    }



    private fun triggerVibration() {

        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager

            vibratorManager.defaultVibrator

        } else {

            @Suppress("DEPRECATION")

            getSystemService(VIBRATOR_SERVICE) as Vibrator

        }



        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))

        } else {

            @Suppress("DEPRECATION")

            vibrator.vibrate(100)

        }

    }



    private fun showResetConfirmationDialog() {

        AlertDialog.Builder(this)

            .setTitle("إعادة ضبط اللعبة")

            .setMessage("هل أنت تأكد من إرجاع جميع المستويات والنقاط والتلميحات للحالة الافتراضية؟")

            .setPositiveButton("نعم") { _, _ ->

                logoHintViewModel.performResetGame()

                Toast.makeText(this, "تم إعادة تمهيد اللعبة بنجاح", Toast.LENGTH_SHORT).show()

            }

            .setNegativeButton("إلغاء", null)

            .show()

    }}