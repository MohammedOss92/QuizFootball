package com.example.football2

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.football2.adabter.LettersAdapter
import com.example.football2.databinding.ActivityQuizBinding
import com.example.football2.db.AppDatabase
import com.example.football2.entity.LogoEntity
import com.example.football2.repository.GameControlRepository
import com.example.football2.repository.HintRepository
import com.example.football2.repository.LogoHintRepository
import com.example.football2.repository.LogoRepository
import com.example.football2.repository.ScoreRepository
import com.example.football2.viewModels.HintViewModel
import com.example.football2.viewModels.LogoHintViewModel
import com.example.football2.viewModels.LogoViewModel
import com.example.football2.viewModels.ViewModelFactory
import kotlinx.coroutines.launch

class QuizActivity : AppCompatActivity() {

    private lateinit var binding: ActivityQuizBinding

    private lateinit var logoViewModel: LogoViewModel
    private lateinit var hintViewModel: HintViewModel
    private lateinit var logoHintViewModel: LogoHintViewModel
    private var previousHintsCount: Int = -1
    private var currentLogoId: Int = 0
    private var currentLevelId: Int = 0
    private var currentLogo: LogoEntity? = null
    private var pendingLetterHintCost = 1
    private var pendingLetterHintScoreCost = 10
    private lateinit var lettersAdapter: LettersAdapter
    private val answerSlots = ArrayList<TextView?>()
    private val slotSourcePositions = HashMap<Int, Int>()
    private var currentAnimator: android.animation.ValueAnimator? = null

    // 🟢 فصل متغيّري وضع الاختيار للتلميحين
    private var isSelectingSlotForLetterHint = false
    private var isSelectingSlotForLetter2Hint = false

    private var isWhistlePlayedForCurrentLogo = false
    private var hintsUsedCount = 0
    private var currentLogosList: List<LogoEntity> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuizBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentLogoId = intent.getIntExtra("LOGO_ID", 0)
        currentLevelId = intent.getIntExtra("LEVEL_ID", 0)

        val database = AppDatabase.getDatabase(this)
        val logoRepo = LogoRepository(database.logoDao(),database.scoreDao())
        val hintRepo = HintRepository(database.hintDao())
        val logoHintRepo = LogoHintRepository(database.logoHintDao())
        val scoreRepo = ScoreRepository(database.scoreDao())
        val gameControlRepo = GameControlRepository(
            database.gameControlDao(),
            database.logoDao(),
            database.levelDao(),
            database.hintDao(),
            database.logoHintDao(),
            database.scoreDao(),

        )

        val factory = ViewModelFactory(
            logoRepository = logoRepo,
            hintRepository = hintRepo,
            logoHintRepository = logoHintRepo,
            gameControlRepository = gameControlRepo,
            scoreRepository = scoreRepo // 👈 هذا هو المكان الصحيح لتمريره لكي يستلمه LogoHintViewModel
        )

        logoViewModel = ViewModelProvider(this, factory)[LogoViewModel::class.java]
        hintViewModel = ViewModelProvider(this, factory)[HintViewModel::class.java]
        logoHintViewModel = ViewModelProvider(this, factory)[LogoHintViewModel::class.java]

        logoViewModel.loadLogosForLevel(currentLevelId)
        hintViewModel.loadCurrentHints()

        observeGameStates()
        setupActions()

        logoHintViewModel.loadHintStateForLogo(currentLogoId)

    }



    private fun observeGameStates() {


//
//        lifecycleScope.launch {
//            hintViewModel.currentHints.collect { hintsCount ->
//                updateHeaderHintCounter(hintsCount)
//            }
//        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                hintViewModel.currentHints.collect { hintsCount ->
                    if (previousHintsCount == -1) {
                        previousHintsCount = hintsCount
                        binding.titleBar.findViewById<TextView>(R.id.scoreValue).text = String.format(java.util.Locale.ENGLISH, "%d", hintsCount)
                    } else if (previousHintsCount != hintsCount) {
                        // التعديل هنا: نمرر scoreValue و scoreAnimText معاً
                        animateScoreCounter(
                            textView = binding.titleBar.findViewById<TextView>(R.id.scoreValue),
                            animTextView = binding.titleBar.findViewById<TextView>(R.id.scoreAnimText),
                            fromValue = previousHintsCount,
                            toValue = hintsCount
                        )
                        previousHintsCount = hintsCount
                    }
                }
            }
        }
//        lifecycleScope.launch {
//            logoViewModel.logos.collect { logosList ->
//                currentLogo = logosList.find { it._loid == currentLogoId }
//                currentLogo?.let { logo ->
//                    val resId = resources.getIdentifier(logo.lo_image, "drawable", packageName)
//                    if (resId != 0) binding.logo.setImageResource(resId)
//
//                    if (logo.lo_completed == "1") {
//                        showCompletedLayout(logo)
//                    } else {
//                        binding.completedLayout.visibility = View.GONE
//
//                        if (!isWhistlePlayedForCurrentLogo) {
//                            playWhistleAnimationAndStartGame(logo)
//                        }
//                    }
//                }
//            }
//        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                logoViewModel.logos.collect { logosList ->
                    currentLogosList = logosList

                    // 🟢 تعريف foundLogo واستخدامه داخل نفس النطاق
                    val foundLogo = logosList.find { it._loid == currentLogoId }
                    if (foundLogo != null) {
                        currentLogo = foundLogo

                        if (foundLogo.lo_completed == "1") {
                            showCompletedLayout(foundLogo)
                        } else if (answerSlots.isEmpty()) {
                            loadLogoData(foundLogo)
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            logoHintViewModel.currentLogoHintState.collect { hintEntity ->
                if (hintEntity != null) {
                    if (hintEntity.hide == 1) {
                        updateHideButtonState(true)
                        applyHideHintIfUnlocked()
                    } else {
                        updateHideButtonState(false)
                    }

                    val letterMask = hintEntity.letter ?: 0
                    if (letterMask > 0) {
                        updateLetterButtonState(true)
                    } else {
                        updateLetterButtonState(false)
                    }

                    updateLetter2ButtonState()

                    if (hintEntity.player == 1) {
                        updatePlayerButtonState(true)
                    } else {
                        updatePlayerButtonState(false)
                    }

                    applyRevealedLettersIfUnlocked()
                }
            }
        }
    }


    private fun animateScoreCounter(textView: TextView, animTextView: TextView, fromValue: Int, toValue: Int) {
        if (fromValue == toValue) {
            textView.text = String.format(java.util.Locale.ENGLISH, "%d", toValue)
            return
        }

        currentAnimator?.cancel()

        val diff = toValue - fromValue
        val isIncreasing = diff > 0
        val activeColor = if (isIncreasing) Color.GREEN else Color.RED
        val originalColor = Color.parseColor("#f35054")

        // 1. إظهار وتفعيل حركة النص الجانبي (+X أو -X)
        showFloatingDelta(animTextView, diff, activeColor)

        // 2. تشغيل عداد الأرقام تدريجياً
        currentAnimator = android.animation.ValueAnimator.ofInt(fromValue, toValue).apply {
            duration = 1000L
            interpolator = android.view.animation.LinearInterpolator()

            addUpdateListener { animation ->
                val animatedValue = animation.animatedValue as Int
                textView.text = String.format(java.util.Locale.ENGLISH, "%d", animatedValue)
            }
        }

        // 3. تأثير تكبير وتصغير العداد الرئيسي
        textView.setTextColor(activeColor)
        textView.animate()
            .scaleX(1.2f)
            .scaleY(1.2f)
            .setDuration(300)
            .withEndAction {
                textView.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(400)
                    .withEndAction {
                        textView.setTextColor(originalColor)
                    }
                    .start()
            }
            .start()

        currentAnimator?.start()
    }

    // دالة إظهار وتطيير النص (+1 / -1)
    private fun showFloatingDelta(animTextView: TextView, diff: Int, color: Int) {
        val symbol = if (diff > 0) "+$diff" else "$diff"
        animTextView.text = symbol
        animTextView.setTextColor(color)

        // إعادة ضبط موقع وشفافية العنصر
        animTextView.visibility = android.view.View.VISIBLE
        animTextView.alpha = 1.0f
        animTextView.translationY = 0f

        // حركة الصعود والأفول (Fly up and fade out)
        animTextView.animate()
            .translationY(-30f) // التحرك للأعلى بمقدار 30 بكسل
            .alpha(0.0f)        // اختفاء تدريجي
            .setDuration(900)
            .withEndAction {
                animTextView.visibility = android.view.View.INVISIBLE
                animTextView.translationY = 0f
            }
            .start()
    }



    private fun resetAllHintButtonsUI() {
        updateHideButtonState(false)
        updateLetterButtonState(false)
        updatePlayerButtonState(false)

        listOf(binding.hide, binding.letter, binding.letter2, binding.player, binding.facebook, binding.info).forEach { button ->
            button.apply {
                isSelected = false
                isActivated = false
                alpha = 1.0f
                scaleX = 1.0f
                scaleY = 1.0f
            }
        }
    }

    private fun loadLogoData(logo: LogoEntity) {
        val resId = resources.getIdentifier(logo.lo_image, "drawable", packageName)
        if (resId != 0) binding.logo.setImageResource(resId)

        // تصفير أزرار المساعدات
        resetAllHintButtonsUI()

        if (logo.lo_completed == "1") {
            showCompletedLayout(logo)
        } else {
            binding.completedLayout.visibility = View.GONE

            if (!isWhistlePlayedForCurrentLogo) {
                playWhistleAnimationAndStartGame(logo)
            } else {
                setupKeyboard(logo.lo_name ?: "")
                applyHideHintIfUnlocked()
                applyRevealedLettersIfUnlocked()
                applySkipHintIfUnlocked() // 🟢 إضافة هذه الدالة هنا

                binding.leftHints.visibility = View.VISIBLE
                binding.rightHints.visibility = View.VISIBLE
                binding.ballsGrid.visibility = View.VISIBLE
            }
        }
    }

    private fun playWhistleAnimationAndStartGame(logo: LogoEntity) {
        isWhistlePlayedForCurrentLogo = true

        binding.leftHints.visibility = View.INVISIBLE
        binding.rightHints.visibility = View.INVISIBLE
        binding.ballsGrid.visibility = View.INVISIBLE

//        try {
//            val mediaPlayer = MediaPlayer.create(this, R.raw.whistle)
//            mediaPlayer?.start()
//            mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
//        } catch (e: Exception) {
//            e.printStackTrace()
//        }
        // تشغيل صوت الصافرة عند التفعيل
        playSound(R.raw.whistle)

        binding.whistle.visibility = View.VISIBLE
        val animShakeWhistle = AnimationUtils.loadAnimation(applicationContext, R.anim.shake_whistle)
        binding.whistle.startAnimation(animShakeWhistle)

        animShakeWhistle.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {}

            override fun onAnimationEnd(animation: Animation?) {
                binding.whistle.visibility = View.GONE

                setupKeyboard(logo.lo_name ?: "")

                applyHideHintIfUnlocked()
                applyRevealedLettersIfUnlocked()

                binding.leftHints.visibility = View.VISIBLE
                binding.rightHints.visibility = View.VISIBLE
                binding.ballsGrid.visibility = View.VISIBLE
            }

            override fun onAnimationRepeat(animation: Animation?) {}
        })
    }

    private fun applyHideHintIfUnlocked() {
        val hintState = logoHintViewModel.currentLogoHintState.value
        if (hintState?.hide == 1 && ::lettersAdapter.isInitialized) {
            val correctAnswer = currentLogo?.lo_name
            if (!correctAnswer.isNullOrEmpty()) {
                lettersAdapter.applyHideHintWithoutAnimation(correctAnswer)
            }
        }
    }

    private fun applyRevealedLettersIfUnlocked() {
        val hintState = logoHintViewModel.currentLogoHintState.value ?: return
        val letterMask = hintState.letter ?: 0
        val correctAnswer = currentLogo?.lo_name ?: return

        if (letterMask <= 0 || answerSlots.isEmpty()) return

        for (i in correctAnswer.indices) {
            if (correctAnswer[i] == ' ') continue

            if ((letterMask and (1 shl i)) != 0) {
                val tvSlot = answerSlots.getOrNull(i) ?: continue

                if (tvSlot.text.toString().isNotEmpty() && tvSlot.text.toString() != "?") {
                    continue
                }

                val correctChar = correctAnswer[i].uppercaseChar()

                tvSlot.text = correctChar.toString()
                tvSlot.setTextColor(Color.YELLOW)

                if (::lettersAdapter.isInitialized) {
                    val gridPosition = findAvailablePositionOfLetter(correctChar)
                    if (gridPosition != null) {
                        slotSourcePositions[i] = gridPosition
                        lettersAdapter.hideLetter(gridPosition)
                    }
                }
            }
        }
    }

    private fun updateHeaderHintCounter(hintsCount: Int) {
        val tvCounterValue = findViewById<TextView>(R.id.tvCounterValue) ?: findViewById<TextView>(R.id.scoreValue)
        val tvCounterLabel = findViewById<TextView>(R.id.tvCounterLabel) ?: findViewById<TextView>(R.id.scoreTitle)

        tvCounterValue?.text = hintsCount.toString()
        tvCounterValue?.setTextColor(Color.parseColor("#7CB342"))
        tvCounterLabel?.text = "HINTS"
        tvCounterLabel?.setTextColor(Color.parseColor("#7CB342"))
    }

    private fun setupActions() {
        binding.skip.setOnClickListener {
            val currentHintState = logoHintViewModel.currentLogoHintState.value
            val isSkipUnlocked = currentHintState?.skip == 1
            val correctAnswer = currentLogo?.lo_name ?: ""

            if (isSkipUnlocked) {
                fillCorrectAnswerUI(correctAnswer)
                currentLogo?.let { showCompletedLayout(it) }
            } else {
                val skipCost = 5
                val skipScoreCost = 50

                AlertDialog.Builder(this)
                    .setTitle("Skip Question")
                    .setMessage("Solve and show the full answer!\nCost : $skipCost hints")
                    .setPositiveButton("OK") { dialog, _ ->
                        handleHintUsage(cost = skipCost, scoreCost = skipScoreCost) {
                            logoHintViewModel.skipedQues(currentLogoId)
                            markLogoAsCompleted(currentLogoId)
                            fillCorrectAnswerUI(correctAnswer)
                            playSound(R.raw.right_crowd)
                            binding.root.postDelayed({
                                currentLogo?.let { showCompletedLayout(it) }
                            }, 500)
                            Toast.makeText(this, "تم تخطي السؤال وإظهار الإجابة!", Toast.LENGTH_SHORT).show()
                        }
                        dialog.dismiss()
                    }
                    .setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
                    .create()
                    .apply {
                        show()
                        getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                        getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
                    }
            }
        }

        binding.titleBar.findViewById<ImageButton>(R.id.back2)?.setOnClickListener {
            finish()
        }

        binding.facebook.setOnClickListener {
            handleHintUsage(cost = 1, scoreCost = 10) {
                logoHintViewModel.unlockFacebookHint(currentLogoId)
                Toast.makeText(this, "تم فتح تلميح فيسبوك", Toast.LENGTH_SHORT).show()
            }
        }

        binding.info.setOnClickListener {
            val currentHintState = logoHintViewModel.currentLogoHintState.value
            val isInfoUnlocked = currentHintState?.info == 1
            val infoMessage = currentLogo?.lo_info ?: "لا توجد معلومات متاحة لهذا النادي"

            if (isInfoUnlocked) {
                showBlackCustomDialog(infoMessage, R.drawable.wikipedia_pressed)
            } else {
                val infoCost = 2
                val infoScoreCost = 20

                AlertDialog.Builder(this)
                    .setTitle("Hints")
                    .setMessage("Show a clue sentence of the answer!\nCost : $infoCost hints")
                    .setPositiveButton("OK") { dialog, _ ->
                        handleHintUsage(cost = infoCost, scoreCost = infoScoreCost) {
                            logoHintViewModel.unlockInfoHint(currentLogoId)
                            showBlackCustomDialog(infoMessage, R.drawable.wikipedia_pressed)
                        }
                        dialog.dismiss()
                    }
                    .setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
                    .create()
                    .apply {
                        show()
                        getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                        getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
                    }
            }
        }

        binding.okInfo.setOnClickListener { binding.infoPopup.visibility = View.GONE }

        binding.player.setOnClickListener {
            val currentHintState = logoHintViewModel.currentLogoHintState.value
            val isPlayerUnlocked = currentHintState?.player == 1
            val playerNameText = currentLogo?.lo_player ?: "لا يتوفر لاعب لهذا النادي"

            val showPlayerPopup = {
                binding.playerName.text = playerNameText
                binding.playerPopup.visibility = View.VISIBLE
            }

            if (isPlayerUnlocked) {
                showPlayerPopup()
            } else {
                val playerCost = 2
                val playerScoreCost = 20

                AlertDialog.Builder(this)
                    .setTitle("Hints")
                    .setMessage("Show one more player!\nCost : $playerCost hints")
                    .setPositiveButton("OK") { dialog, _ ->
                        handleHintUsage(cost = playerCost, scoreCost = playerScoreCost) {
                            logoHintViewModel.unlockPlayerHint(currentLogoId)
                            showPlayerPopup()
                        }
                        dialog.dismiss()
                    }
                    .setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
                    .create()
                    .apply {
                        show()
                        getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                        getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
                    }
            }
        }

        binding.okPlayer.setOnClickListener { binding.playerPopup.visibility = View.GONE }

        binding.nextLogoButton.setOnClickListener { navigateToNextLogo() }
        binding.prevLogoButton.setOnClickListener { navigateToPrevLogo() }

        fun openLetterHintDialog(isSecondType: Boolean, cost: Int = 1, scoreCost: Int = 10) {
            playSound(R.raw.kick)
            val currentHints = hintViewModel.currentHints.value ?: 0
            if (currentHints < cost) {
                Toast.makeText(this, "لا توجد نقاط كافية! تحتاج إلى $cost تلميحات", Toast.LENGTH_SHORT).show()
                return
            }

            AlertDialog.Builder(this)
                .setTitle("Hints")
                .setMessage("Show one letter!\nCost : $cost hint")
                .setPositiveButton("OK") { dialog, _ ->
                    pendingLetterHintCost = cost
                    pendingLetterHintScoreCost = scoreCost
                    isSelectingSlotForLetterHint = !isSecondType
                    isSelectingSlotForLetter2Hint = isSecondType
                    showQuestionMarksForHint()
                    dialog.dismiss()
                }
                .setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
                .create()
                .apply {
                    show()
                    getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                    getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
                }
        }

        binding.letter.setOnClickListener { openLetterHintDialog(isSecondType = false, cost = 1, scoreCost = 10) }
        binding.letter2.setOnClickListener { openLetterHintDialog(isSecondType = true, cost = 1, scoreCost = 10) }

        binding.hide.setOnClickListener {
            val hideCost = 2
            val hideScoreCost = 20

            AlertDialog.Builder(this)
                .setTitle("Hints")
                .setMessage("Remove the wrong letters!\nCost : $hideCost hints")
                .setPositiveButton("OK") { dialog, _ ->
                    handleHintUsage(cost = hideCost, scoreCost = hideScoreCost) {
                        val correctAnswer = currentLogo?.lo_name
                        if (!correctAnswer.isNullOrEmpty()) {
                            if (::lettersAdapter.isInitialized) {
                                removeWrongLettersFromSlots(correctAnswer)
                                lettersAdapter.removeWrongLettersWithAnimation(correctAnswer, binding.ballsGrid)
                            }
                            playSound(R.raw.explosion)
                            updateHideButtonState(true)
                            logoHintViewModel.unlockHideHint(currentLogoId)
                        }
                    }
                    dialog.dismiss()
                }
                .setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
                .create()
                .apply {
                    show()
                    getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                    getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
                }
        }
    }

    private fun setupActions2() {
//

        binding.skip.setOnClickListener {
            val currentHintState = logoHintViewModel.currentLogoHintState.value
            val isSkipUnlocked = currentHintState?.skip == 1
            val correctAnswer = currentLogo?.lo_name ?: ""

            if (isSkipUnlocked) {
                // إذا كان متخطى/محلول مسبقاً، اعرض الإجابة فوراً واعرض واجهة الاكتمال
                fillCorrectAnswerUI(correctAnswer)
                currentLogo?.let { showCompletedLayout(it) }
            } else {
                val skipCost = 5
                val builder = AlertDialog.Builder(this)
                builder.setTitle("Skip Question")
                builder.setMessage("Solve and show the full answer!\nCost : 1 hint")

                builder.setPositiveButton("OK") { dialog, _ ->
                    handleHintUsage(cost = skipCost) {
                        // 1. تحديث حالة التخطي والتلميح في قاعدة البيانات عبر ViewModel
                        logoHintViewModel.skipedQues(currentLogoId)

                        // 2. تعليم الشعار كمكتمل محلياً وفي قاعدة البيانات
                        markLogoAsCompleted(currentLogoId)

                        // 3. عرض الإجابة الكاملة في الواجهة باللون الأصفر
                        fillCorrectAnswerUI(correctAnswer)

                        // 4. تشغيل صوت النجاح وعرض واجهة الاكتمال بعد تأخير بسيط
                        playSound(R.raw.right_crowd)

                        binding.root.postDelayed({
                            currentLogo?.let { showCompletedLayout(it) }
                        }, 500)

                        Toast.makeText(this, "تم تخطي السؤال وإظهار الإجابة!", Toast.LENGTH_SHORT).show()
                    }
                    dialog.dismiss()
                }

                builder.setNegativeButton("CANCEL") { dialog, _ ->
                    dialog.dismiss()
                }

                val dialog = builder.create()
                dialog.show()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
            }
        }

        binding.titleBar.findViewById<ImageButton>(R.id.back2)?.setOnClickListener {
            finish()
        }

        binding.facebook.setOnClickListener {
            handleHintUsage {
                logoHintViewModel.unlockFacebookHint(currentLogoId)
                Toast.makeText(this, "تم فتح تلميح فيسبوك", Toast.LENGTH_SHORT).show()
            }
        }

        binding.info.setOnClickListener {
            val currentHintState = logoHintViewModel.currentLogoHintState.value
            val isInfoUnlocked = currentHintState?.info == 1
            val infoMessage = currentLogo?.lo_info ?: "لا توجد معلومات متاحة لهذا النادي"

            if (isInfoUnlocked) {
                showBlackCustomDialog(infoMessage, R.drawable.wikipedia_pressed)
            } else {
                val builder = AlertDialog.Builder(this)
                builder.setTitle("Hints")
                builder.setMessage("Show a clue sentence of the answer!\nCost : 1 hint")

                builder.setPositiveButton("OK") { dialog, _ ->
                    handleHintUsage(cost =2) {
                        logoHintViewModel.unlockInfoHint(currentLogoId)
                        showBlackCustomDialog(infoMessage, R.drawable.wikipedia_pressed)
                    }
                    dialog.dismiss()
                }
                builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }

                val dialog = builder.create()
                dialog.show()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
            }
        }
///qqqqq
        binding.okInfo.setOnClickListener { binding.infoPopup.visibility = View.GONE }

        binding.player.setOnClickListener {
            val currentHintState = logoHintViewModel.currentLogoHintState.value
            val isPlayerUnlocked = currentHintState?.player == 1
            val playerNameText = currentLogo?.lo_player ?: "لا يتوفر لاعب لهذا النادي"

            val showPlayerPopup = {
                binding.playerName.text = playerNameText
                binding.playerPopup.visibility = View.VISIBLE
            }

            if (isPlayerUnlocked) {
                showPlayerPopup()
            } else {
                val builder = AlertDialog.Builder(this)
                builder.setTitle("Hints")
                builder.setMessage("Show one more player!\nCost : 1 hint")

                builder.setPositiveButton("OK") { dialog, _ ->
                    handleHintUsage(cost=2) {
                        logoHintViewModel.unlockPlayerHint(currentLogoId)
                        showPlayerPopup()
                    }
                    dialog.dismiss()
                }

                builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }

                val dialog = builder.create()
                dialog.show()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
            }
        }

        binding.okPlayer.setOnClickListener { binding.playerPopup.visibility = View.GONE }

        binding.nextLogoButton.setOnClickListener { navigateToNextLogo() }
        binding.prevLogoButton.setOnClickListener { navigateToPrevLogo() }



//        binding.letter.setOnClickListener {
//            playSound(R.raw.kick)
//
//            // 1. التحقق أولاً من وجود نقاط كافية قبل إظهار النافذة
//            if (hintViewModel.currentHints.value <= 0) {
//                Toast.makeText(this, "لا توجد نقاط كافية!", Toast.LENGTH_SHORT).show()
//                return@setOnClickListener
//            }
//
//            val builder = AlertDialog.Builder(this)
//            builder.setTitle("Hints")
//            builder.setMessage("Show one letter!\nCost : 1 hint")
//
//            builder.setPositiveButton("OK") { dialog, _ ->
//                // 2. إظهار علامات الاستفهام فقط بدون تنفيذ الخصم هنا
//                isSelectingSlotForLetter2Hint = false
//                isSelectingSlotForLetterHint = true
//                showQuestionMarksForHint()
//                dialog.dismiss()
//            }
//
//            builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
//
//            val dialog = builder.create()
//            dialog.show()
//            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
//            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
//        }
//
//        // 🟢 الزر الثاني: ينشط isSelectingSlotForLetter2Hint
//        binding.letter2.setOnClickListener {
//            val builder = AlertDialog.Builder(this)
//            builder.setTitle("Hints")
//            builder.setMessage("Show one letter!\nCost : 1 hint")
//
//            builder.setPositiveButton("OK") { dialog, _ ->
//
//                    isSelectingSlotForLetterHint = false
//                    isSelectingSlotForLetter2Hint = true
//                    showQuestionMarksForHint()
//
//                dialog.dismiss()
//            }
//            builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
//            val dialog = builder.create()
//            dialog.show()
//            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
//            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
//        }

        // 🟢 الزر الأول: كشف حرف (تكلفة 1)
        binding.letter.setOnClickListener {
            playSound(R.raw.kick)

            val cost = 1
            val currentHints = hintViewModel.currentHints.value ?: 0

            // 1. التحقق من وجود نقاط كافية قبل إظهار النافذة
            if (currentHints < cost) {
                Toast.makeText(this, "لا توجد نقاط كافية! تحتاج إلى $cost تلميحات", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val builder = AlertDialog.Builder(this)
            builder.setTitle("Hints")
            builder.setMessage("Show one letter!\nCost : $cost hint")

            builder.setPositiveButton("OK") { dialog, _ ->
                // 2. تفعيل التحديد وإظهار علامات الاستفهام دون خصم الآن
                isSelectingSlotForLetter2Hint = false
                isSelectingSlotForLetterHint = true
                showQuestionMarksForHint()
                dialog.dismiss()
            }

            builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }

            val dialog = builder.create()
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
        }

// 🟢 الزر الثاني: كشف حرف بالطريقة الثانية (تكلفة 1 أو حسب ما تحدده)
        binding.letter2.setOnClickListener {
            playSound(R.raw.kick)

            val cost = 1
            val currentHints = hintViewModel.currentHints.value ?: 0

            // 1. التحقق من وجود نقاط كافية
            if (currentHints < cost) {
                Toast.makeText(this, "لا توجد نقاط كافية! تحتاج إلى $cost تلميحات", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val builder = AlertDialog.Builder(this)
            builder.setTitle("Hints")
            builder.setMessage("Show one letter!\nCost : $cost hint")

            builder.setPositiveButton("OK") { dialog, _ ->
                isSelectingSlotForLetterHint = false
                isSelectingSlotForLetter2Hint = true
                showQuestionMarksForHint()
                dialog.dismiss()
            }

            builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }

            val dialog = builder.create()
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
        }

        binding.hide.setOnClickListener {
            val builder = AlertDialog.Builder(this)
            builder.setTitle("Hints")
            builder.setMessage("Remove the wrong letters!\nCost : 2 hints")

            builder.setPositiveButton("OK") { dialog, _ ->
                // 🟢 هنا تحدد التلميحات (cost) وقيمة الخصم (scoreCost) كما تريد لكل زر
                handleHintUsage(cost = 2, scoreCost = 20) {
                    val correctAnswer = currentLogo?.lo_name
                    if (!correctAnswer.isNullOrEmpty()) {
                        if (::lettersAdapter.isInitialized) {
                            removeWrongLettersFromSlots(correctAnswer)
                            lettersAdapter.removeWrongLettersWithAnimation(correctAnswer, binding.ballsGrid)
                        }

                        //                        try {
//                            val mediaPlayer = MediaPlayer.create(this, R.raw.explosion)
//                            mediaPlayer?.start()
//                            mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
//                        } catch (e: Exception) {
//                            e.printStackTrace()
//                        }
                        playSound(R.raw.explosion)
                        updateHideButtonState(true)
                        logoHintViewModel.unlockHideHint(currentLogoId)
                    }
                }
                dialog.dismiss()
            }

            builder.setNegativeButton("CANCEL") { dialog, _ -> dialog.dismiss() }
            val dialog = builder.create()
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#9C27B0"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9C27B0"))
        }



    }

    private fun applySkipHintIfUnlocked() {
        val hintState = logoHintViewModel.currentLogoHintState.value
        if (hintState?.skip == 1) {
            val correctAnswer = currentLogo?.lo_name
            if (!correctAnswer.isNullOrEmpty()) {
                fillCorrectAnswerUI(correctAnswer)
                currentLogo?.let { showCompletedLayout(it) }
            }
        }
    }

    private fun removeWrongLettersFromSlots(correctAnswer: String) {
        for (i in answerSlots.indices) {
            val slot = answerSlots[i] ?: continue

            if (slot.currentTextColor == Color.YELLOW) {
                continue
            }

            val enteredText = slot.text.toString().trim()

            if (enteredText.isEmpty() || enteredText == "?") {
                continue
            }

            val enteredChar = enteredText.first().uppercaseChar()

            val correctChar = correctAnswer
                .replace(" ", "")
                .getOrNull(
                    answerSlots
                        .subList(0, i + 1)
                        .count { it != null } - 1
                )
                ?.uppercaseChar()

            if (correctChar != null && enteredChar != correctChar) {
                val gridPosition = slotSourcePositions[i]

                if (gridPosition != null) {
                    slotSourcePositions.remove(i)
                }

                slot.text = ""
                slot.setBackgroundResource(R.drawable.hint_background)
            }
        }
    }

    private fun showQuestionMarksForHint() {
        for (i in answerSlots.indices) {
            val tvSlot = answerSlots[i]
            if (tvSlot != null && tvSlot.text.isEmpty()) {
                tvSlot.text = "?"
                tvSlot.setTextColor(Color.GRAY)
            }
        }
    }

    private fun clearQuestionMarks() {
        for (tvSlot in answerSlots) {
            if (tvSlot != null && tvSlot.text == "?") {
                tvSlot.text = ""
                tvSlot.setTextColor(Color.WHITE)
            }
        }
    }

    // 🟢 تنفيذ كشف حرف للزر الأول مع الحفظ في الـ ViewModel
    private fun revealLetterAtSlot1(slotIndex: Int) {
        if (!isSelectingSlotForLetterHint) return

        val correctAnswer = currentLogo?.lo_name ?: return
        val selectedSlot = answerSlots.getOrNull(slotIndex) ?: return

        if (selectedSlot.text.toString().trim() != "?") return
        if (correctAnswer.getOrNull(slotIndex) == ' ') return

        val correctChar = correctAnswer[slotIndex].uppercaseChar()
//        val correctChar = correctAnswer[slotIndex]
        clearQuestionMarks()
        isSelectingSlotForLetterHint = false

        selectedSlot.text = correctChar.toString()
        selectedSlot.setTextColor(Color.YELLOW)

        val gridPosition = findAvailablePositionOfLetter(correctChar)
        if (gridPosition != null) {
            slotSourcePositions[slotIndex] = gridPosition
            lettersAdapter.hideLetter(gridPosition)
        }

        logoHintViewModel.unlockLetterHintAt(currentLogoId, slotIndex)
        updateLetterButtonState(true)
        checkAnswerComplete()
    }

    // 🟢 تنفيذ كشف حرف مخصص للزر الثاني بدون حفظ الحرف كـ Letter Mask دائم
    private fun revealLetterAtSlot12(slotIndex: Int) {
        if (!isSelectingSlotForLetter2Hint) return

        val correctAnswer = currentLogo?.lo_name ?: return
        val selectedSlot = answerSlots.getOrNull(slotIndex) ?: return

        if (selectedSlot.text.toString().trim() != "?") return
        if (correctAnswer.getOrNull(slotIndex) == ' ') return

        val correctChar = correctAnswer[slotIndex].uppercaseChar()
//        val correctChar = correctAnswer[slotIndex]

        clearQuestionMarks()
        isSelectingSlotForLetter2Hint = false

        selectedSlot.text = correctChar.toString()
        selectedSlot.setTextColor(Color.YELLOW)

        val gridPosition = findAvailablePositionOfLetter(correctChar)
        if (gridPosition != null) {
            slotSourcePositions[slotIndex] = gridPosition
            lettersAdapter.hideLetter(gridPosition)
        }
        logoHintViewModel.unlockLetterHintAt(currentLogoId, slotIndex)

        updateLetter2ButtonState()
        checkAnswerComplete()
    }

    // 🟢 تنفيذ كشف حرف للزر الأول مع الحفظ في الـ ViewModel والخصم بأنيميشن
    // 🟢 تنفيذ كشف حرف للزر الأول بدون خصم إضافي
    // 🟢 تنفيذ كشف حرف للزر الأول مع الخصم فور ظهور الحرف
    private fun revealLetterAtSlot(slotIndex: Int) {
        if (!isSelectingSlotForLetterHint) return

        val correctAnswer = currentLogo?.lo_name ?: return
        val selectedSlot = answerSlots.getOrNull(slotIndex) ?: return

        if (selectedSlot.text.toString().trim() != "?") return
        if (correctAnswer.getOrNull(slotIndex) == ' ') return

        val correctChar = correctAnswer[slotIndex].uppercaseChar()
        val costToUse = pendingLetterHintCost
        val scoreCostToUse = pendingLetterHintScoreCost

        clearQuestionMarks()
        isSelectingSlotForLetterHint = false

        // 1. إظهار الحرف في الـ Slot وتلوينه
        selectedSlot.text = correctChar.toString()
        selectedSlot.setTextColor(Color.YELLOW)

        // 2. خصم التلميح وتطبيق خصم النقاط المحدد لهذا الزر
        handleHintUsage(cost = costToUse, scoreCost = scoreCostToUse) {
            val gridPosition = findAvailablePositionOfLetter(correctChar)
            if (gridPosition != null) {
                slotSourcePositions[slotIndex] = gridPosition
                lettersAdapter.hideLetter(gridPosition)
            }

            logoHintViewModel.unlockLetterHintAt(currentLogoId, slotIndex)
            updateLetterButtonState(true)

            pendingLetterHintCost = 1
            pendingLetterHintScoreCost = 10

            checkAnswerComplete()
        }
    }

    private fun revealLetterAtSlot2(slotIndex: Int) {
        if (!isSelectingSlotForLetter2Hint) return

        val correctAnswer = currentLogo?.lo_name ?: return
        val selectedSlot = answerSlots.getOrNull(slotIndex) ?: return

        if (selectedSlot.text.toString().trim() != "?") return
        if (correctAnswer.getOrNull(slotIndex) == ' ') return

        val correctChar = correctAnswer[slotIndex].uppercaseChar()
        val costToUse = pendingLetterHintCost
        val scoreCostToUse = pendingLetterHintScoreCost

        clearQuestionMarks()
        isSelectingSlotForLetter2Hint = false

        // 1. إظهار الحرف في الـ Slot وتلوينه
        selectedSlot.text = correctChar.toString()
        selectedSlot.setTextColor(Color.YELLOW)

        // 2. خصم التلميح وتطبيق خصم النقاط المحدد لهذا الزر
        handleHintUsage(cost = costToUse, scoreCost = scoreCostToUse) {
            val gridPosition = findAvailablePositionOfLetter(correctChar)
            if (gridPosition != null) {
                slotSourcePositions[slotIndex] = gridPosition
                lettersAdapter.hideLetter(gridPosition)
            }

            logoHintViewModel.unlockLetterHintAt(currentLogoId, slotIndex)
            updateLetter2ButtonState()

            pendingLetterHintCost = 1
            pendingLetterHintScoreCost = 10

            checkAnswerComplete()
        }
    }

    private fun findAvailablePositionOfLetter(targetChar: Char): Int? {
        if (!::lettersAdapter.isInitialized) return null

        val usedPositions = slotSourcePositions.values.toSet()

        for (i in 0 until lettersAdapter.getItemCountSize()) {
            val letter = lettersAdapter.getLetterAt(i)
            if (letter.uppercaseChar() == targetChar.uppercaseChar() && !usedPositions.contains(i)) {
                return i
            }

//            if (letter == targetChar && !usedPositions.contains(i)) {
//                return i
//            }
        }
        return null
    }

    private fun updateLetterButtonState(isUsed: Boolean) {
        binding.letter.isSelected = isUsed
        binding.letter.alpha = if (isUsed) 0.5f else 1.0f
    }

    private fun updateLetter2ButtonState() {
        binding.letter2.isEnabled = true
        binding.letter2.alpha = 1.0f
    }

    private fun updateHideButtonState(isUsed: Boolean) {
        binding.hide.isSelected = isUsed
        binding.hide.alpha = if (isUsed) 0.5f else 1.0f
    }

    private fun updatePlayerButtonState(isUsed: Boolean) {
        binding.player.isSelected = isUsed
        binding.player.alpha = if (isUsed) 0.5f else 1.0f
    }

    fun showBlackCustomDialog(message: String, imageResId: Int) {
        val builder = AlertDialog.Builder(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_hint_info, null)
        builder.setView(dialogView)

        val dialog = builder.create()

        val ivDialogIcon = dialogView.findViewById<ImageView>(R.id.ivDialogIcon)
        val tvDialogMessage = dialogView.findViewById<TextView>(R.id.tvDialogMessage)
        val btnOk = dialogView.findViewById<Button>(R.id.btnOk)

        ivDialogIcon.setImageResource(imageResId)
        tvDialogMessage.text = message

        btnOk.setOnClickListener { dialog.dismiss() }

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun setupKeyboard(correctAnswer: String) {
        val shuffledLetters = generateShuffledLetters(correctAnswer)

        lettersAdapter = LettersAdapter(this, shuffledLetters) { position, letter ->
            addLetterToAnswer(position, letter)
        }
        binding.ballsGrid.adapter = lettersAdapter

        binding.spacesGrid1.removeAllViews()
        binding.spacesGrid2.removeAllViews()
        answerSlots.clear()
        slotSourcePositions.clear()

        for (i in correctAnswer.indices) {
            if (correctAnswer[i] == ' ') {
                val spaceView = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(24, 10)
                }
                binding.spacesGrid1.addView(spaceView)
                answerSlots.add(null)
            } else {
                val slotView = LayoutInflater.from(this).inflate(R.layout.item_letter_ball, binding.spacesGrid1, false) as FrameLayout
                val tvSlot = slotView.findViewById<TextView>(R.id.tvLetter)

                tvSlot.text = ""
                tvSlot.setBackgroundResource(R.drawable.hint_background)

                val slotIndex = i

                // 🟢 تحديد أي الدالتين سيتم تنفيذها بناءً على الزر المضغوط
                slotView.setOnClickListener {
                    when {
                        isSelectingSlotForLetterHint -> revealLetterAtSlot(slotIndex)
                        isSelectingSlotForLetter2Hint -> revealLetterAtSlot2(slotIndex)
                        else -> removeLetterFromAnswer(slotIndex)
                    }
                }

                if (i < 8) {
                    binding.spacesGrid1.addView(slotView)
                } else {
                    binding.spacesGrid2.addView(slotView)
                }

                answerSlots.add(tvSlot)
            }
        }
    }

    private fun addLetterToAnswer(gridPosition: Int, letter: Char) {
        if (isSelectingSlotForLetterHint || isSelectingSlotForLetter2Hint) {
            clearQuestionMarks()
            isSelectingSlotForLetterHint = false
            isSelectingSlotForLetter2Hint = false
        }

        for (i in answerSlots.indices) {
            val tvSlot = answerSlots[i]
            if (tvSlot != null && tvSlot.text.isEmpty()) {
//
//                try {
//                    val mediaPlayer = MediaPlayer.create(this, R.raw.kick)
//                    mediaPlayer?.start()
//                    mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
//                } catch (e: Exception) {
//                    e.printStackTrace()
//                }
                // تشغيل صوت النقر على الكرات
                playSound(R.raw.kick)

                tvSlot.text = letter.toString()
                tvSlot.setTextColor(Color.WHITE)
                slotSourcePositions[i] = gridPosition
                lettersAdapter.hideLetter(gridPosition)
                checkAnswerComplete()
                break
            }
        }
    }

    private fun removeLetterFromAnswer(slotIndex: Int) {
        val tvSlot = answerSlots[slotIndex]
        if (tvSlot != null && tvSlot.text.isNotEmpty()) {
            if (tvSlot.currentTextColor == Color.YELLOW) {
                return
            }

//            try {
//                val mediaPlayer = MediaPlayer.create(this, R.raw.space)
//                mediaPlayer?.start()
//                mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
//            } catch (e: Exception) {
//                e.printStackTrace()
//            }
            playSound(R.raw.space)

            val originalGridPos = slotSourcePositions[slotIndex]
            if (originalGridPos != null) {
                lettersAdapter.showLetter(originalGridPos)
            }
            tvSlot.text = ""
            slotSourcePositions.remove(slotIndex)
        }
    }




    private fun checkAnsw0erComplete() {
        val currentEnteredAnswer = answerSlots.map { it?.text ?: "" }.joinToString("").trim()
        val realAnswer = currentLogo?.lo_name?.replace(" ", "")?.trim() ?: ""

        if (currentEnteredAnswer.length == realAnswer.length) {
            if (currentEnteredAnswer.equals(realAnswer, ignoreCase = true)) {
//                try {
//                    val mediaPlayer = MediaPlayer.create(this, R.raw.right_crowd)
//                    mediaPlayer?.start()
//                    mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
//                } catch (e: Exception) {
//                    e.printStackTrace()
//                }
                playSound(R.raw.right_crowd)

                hintViewModel.rewardHints(2)
                Toast.makeText(applicationContext, "+2 Hints!", Toast.LENGTH_SHORT).show()
                logoHintViewModel.submitCorrectAnswer(currentLogoId, 100, currentLevelId)

                binding.root.postDelayed({
                    currentLogo?.let { showCompletedLayout(it) }
                }, 300)


            } else {
                if (hintViewModel.currentHints.value > 0) {
                    hintViewModel.useHint()
                    Toast.makeText(applicationContext, "-1 Hint!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(applicationContext, "إجابة خاطئة!", Toast.LENGTH_SHORT).show()
                }

                try {
                    val mediaPlayer = MediaPlayer.create(this, R.raw.wrong_crowd)
                    mediaPlayer?.start()
                    mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                binding.wrong.visibility = View.VISIBLE

                binding.root.postDelayed({
                    binding.wrong.visibility = View.GONE

                    for (i in answerSlots.indices) {
                        removeLetterFromAnswer(i)
                    }
                }, 1500)
            }
        }
    }

    private fun checkAnswerComplete2() {
        val currentEnteredAnswer = answerSlots.map { it?.text ?: "" }.joinToString("").trim()
        val realAnswer = currentLogo?.lo_name?.replace(" ", "")?.trim() ?: ""

        if (currentEnteredAnswer.length == realAnswer.length) {
            if (currentEnteredAnswer.equals(realAnswer, ignoreCase = true)) {
                playSound(R.raw.right_crowd)

                // 1. تحديث الشعار الحالي في الذاكرة والقائمة المحلية فوراً
                currentLogo?.lo_completed = "1"
                currentLogosList.find { it._loid == currentLogoId }?.lo_completed = "1"

                hintViewModel.rewardHints(2)
                Toast.makeText(applicationContext, "+2 Hints!", Toast.LENGTH_SHORT).show()
                logoHintViewModel.submitCorrectAnswer(currentLogoId, 100, currentLevelId)

                binding.root.postDelayed({
                    currentLogo?.let { showCompletedLayout(it) }
                }, 300)

            } else {
                if (hintViewModel.currentHints.value > 0) {
                    hintViewModel.useHint()
                    Toast.makeText(applicationContext, "-1 Hint!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(applicationContext, "إجابة خاطئة!", Toast.LENGTH_SHORT).show()
                }

                playSound(R.raw.wrong_crowd)
                binding.wrong.visibility = View.VISIBLE

                binding.root.postDelayed({
                    binding.wrong.visibility = View.GONE
                    for (i in answerSlots.indices) {
                        removeLetterFromAnswer(i)
                    }
                }, 1500)
            }
        }
    }

    private fun checkAnswerComplete() {
        val currentEnteredAnswer = answerSlots.map { it?.text ?: "" }.joinToString("").trim()
        val realAnswer = currentLogo?.lo_name?.replace(" ", "")?.trim() ?: ""

        if (currentEnteredAnswer.length == realAnswer.length) {
            if (currentEnteredAnswer.equals(realAnswer, ignoreCase = true)) {
                playSound(R.raw.right_crowd)

                // 1. تحديث الشعار الحالي في الذاكرة والقائمة المحلية فوراً
                currentLogo?.lo_completed = "1"
                currentLogosList.find { it._loid == currentLogoId }?.lo_completed = "1"

                hintViewModel.rewardHints(2)
                Toast.makeText(applicationContext, "+2 Hints!", Toast.LENGTH_SHORT).show()

                // 🟢 2. الحساب الصحيح والآمن بدون أخطاء مطبعية
                val finalPoints = maxOf(100 - (hintsUsedCount * 10), 10)

                // 🟢 3. إرسال النقاط المخفضة (finalPoints) لتضاف لجدول الـ Score ولنقاط الشعار معاً
                logoHintViewModel.submitCorrectAnswer(currentLogoId, finalPoints, currentLevelId)



                binding.root.postDelayed({
                    currentLogo?.let { showCompletedLayout(it) }
                }, 300)

            } else {
                if (hintViewModel.currentHints.value > 0) {
                    hintViewModel.useHint()
                    Toast.makeText(applicationContext, "-1 Hint!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(applicationContext, "إجابة خاطئة!", Toast.LENGTH_SHORT).show()
                }

                playSound(R.raw.wrong_crowd)
                binding.wrong.visibility = View.VISIBLE

                binding.root.postDelayed({
                    binding.wrong.visibility = View.GONE
                    for (i in answerSlots.indices) {
                        removeLetterFromAnswer(i)
                    }
                }, 1500)
            }
        }
    }
    // دالة تعبئة الإجابة الصحيحة كاملة في الخانات باللون الأصفر
    private fun fillCorrectAnswerUI(correctAnswer: String) {
        val cleanAnswer = correctAnswer.replace(" ", "").trim()
        if (cleanAnswer.isEmpty() || answerSlots.isEmpty()) return

        // 1. مسح الخانات المعبأة سابقاً (باستثناء الأحرف الثابتة إن وجدت)
        for (i in answerSlots.indices) {
            val tvSlot = answerSlots.getOrNull(i) ?: continue
            if (tvSlot.currentTextColor != Color.YELLOW) {
                tvSlot.text = ""
            }
        }

        // 2. تعبئة الإجابة كاملة حرفاً بحرف وتلوينها باللون الأصفر
        var slotIndex = 0
        for (i in cleanAnswer.indices) {
            // تخطي الخانات الفارغة (التي تمثل مسافات في answerSlots)
            while (slotIndex < answerSlots.size && answerSlots[slotIndex] == null) {
                slotIndex++
            }

            val tvSlot = answerSlots.getOrNull(slotIndex) ?: break
            val correctChar = cleanAnswer[i].uppercaseChar()

            tvSlot.text = correctChar.toString()
            tvSlot.setTextColor(Color.YELLOW)

            // إخفاء الحرف من شبكة الكيبورد السفلية إن وجد
            val gridPosition = findAvailablePositionOfLetter(correctChar)
            if (gridPosition != null) {
                slotSourcePositions[slotIndex] = gridPosition
                if (::lettersAdapter.isInitialized) {
                    lettersAdapter.hideLetter(gridPosition)
                }
            }
            slotIndex++
        }
    }

    // دالة تحديث حالة الشعار كـ مكتمل محلياً وفي الـ ViewModel
    private fun markLogoAsC2ompleted(logoId: Int) {
        currentLogo?.lo_completed = "1"
        currentLogosList.find { it._loid == logoId }?.lo_completed = "1"

        // إرسال التحديث لـ ViewModel
        logoHintViewModel.submitCorrectAnswer(logoId, 100, currentLevelId)
    }

    private fun markLogoAsCompleted(logoId: Int) {
        currentLogo?.lo_completed = "1"
        currentLogosList.find { it._loid == logoId }?.lo_completed = "1"

        // 🟢 حساب النقاط المخفضة بناءً على عدد المساعدات (تنقص 10 عن كل مساعدة، بحد أدنى 10)
        val finalPoints = maxOf(100 - (hintsUsedCount * 10), 10)

        // إرسال التحديث لـ ViewModel بالنقاط المخفضة الجديدة
        logoHintViewModel.submitCorrectAnswer(logoId, finalPoints, currentLevelId)
    }

    private fun generateShuffledLetters(answer: String): List<Char> {
        val cleanAnswer = answer.replace(" ", "").uppercase().trim()
        val lettersList = cleanAnswer.toMutableList()
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"

        while (lettersList.size < 18) {
            val randomChar = alphabet.random()
            if (lettersList.count { it == randomChar } < 2) {
                lettersList.add(randomChar)
            }
        }
        return lettersList.shuffled()
    }

    private fun generateShuffledLetters2(answer: String): List<Char> {
        // إزالة الفراغات والاحتفاظ بالحروف العربية
        val cleanAnswer = answer.replace(" ", "").trim()
        val lettersList = cleanAnswer.toMutableList()

        // الأبجدية العربية
        val arabicAlphabet = "أبتثجحخدذرزسشصضطظعغفقكلمنهوي"

        // ملء الشبكة حتى 18 حرفاً بحروف عربية عشوائية
        while (lettersList.size < 18) {
            val randomChar = arabicAlphabet.random()
            if (lettersList.count { it == randomChar } < 2) {
                lettersList.add(randomChar)
            }
        }
        return lettersList.shuffled()
    }

//    private inline fun handleHintUsage(onHintUnlocked: () -> Unit) {
//        if (hintViewModel.currentHints.value > 0) {
//            hintViewModel.useHint()
//            onHintUnlocked()
//        } else {
//            Toast.makeText(this, "لا يوجد رصيد مساعدات كافٍ!", Toast.LENGTH_SHORT).show()
//        }
//    }

    private inline fun handleHintUsage(
        cost: Int = 1,
        scoreCost: Int = 10,
        crossinline onHintUnlocked: () -> Unit
    ) {
        val currentHints = hintViewModel.currentHints.value ?: 0

        if (currentHints >= cost) {
            hintViewModel.useHint(cost)
            hintsUsedCount += (scoreCost / 10).coerceAtLeast(1)
            onHintUnlocked()
        } else {
            Toast.makeText(
                this,
                "لا يوجد رصيد مساعدات كافٍ! تحتاج إلى $cost تلميحات",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showCompletedLayout(logo: LogoEntity) {
        binding.leftHints.visibility = View.GONE
        binding.rightHints.visibility = View.GONE
        binding.ballsGrid.visibility = View.GONE

        binding.completedLayout.visibility = View.VISIBLE
        binding.loName.text = logo.lo_name
        binding.points.text = "${logo.lo_points} Pt"
    }

    private fun navigateToNextLogo() {
        if (currentLogosList.isEmpty()) {
            Toast.makeText(this, "جاري تحميل البيانات...", Toast.LENGTH_SHORT).show()
            return
        }

        val currentIndex = currentLogosList.indexOfFirst { it._loid == currentLogoId }
        if (currentIndex != -1 && currentIndex < currentLogosList.size - 1) {
            val nextLogo = currentLogosList[currentIndex + 1]
            switchLogo(nextLogo._loid)
        } else {
            Toast.makeText(this, "هذا هو الشعار الأخير في هذا المستوى!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun navigateToPrevLogo() {
        if (currentLogosList.isEmpty()) {
            Toast.makeText(this, "جاري تحميل البيانات...", Toast.LENGTH_SHORT).show()
            return
        }

        val currentIndex = currentLogosList.indexOfFirst { it._loid == currentLogoId }
        if (currentIndex > 0) {
            val prevLogo = currentLogosList[currentIndex - 1]
            switchLogo(prevLogo._loid)
        } else {
            Toast.makeText(this, "هذا هو الشعار الأول!", Toast.LENGTH_SHORT).show()
        }
    }



    private fun switchLogo(newLogoId: Int?) {
        if (newLogoId == null) return

        currentLogoId = newLogoId
        isWhistlePlayedForCurrentLogo = true // تفادي تكرار صافرة البداية في كل تنقل

        // 1. إعادة ضبط كافة متغيرات المساعدات المحددة
        isSelectingSlotForLetterHint = false
        isSelectingSlotForLetter2Hint = false

        // 2. تفريغ المصفوفات والـ Views القديمة فوراً
        answerSlots.clear()
        slotSourcePositions.clear()
        binding.spacesGrid1.removeAllViews()
        binding.spacesGrid2.removeAllViews()

        // 3. إعادة تصفير خلفيات وحالات الأزرار في الـ UI
        resetAllHintButtonsUI()

        // 4. تحميل حالة التلميحات للشعار الجديد
        logoHintViewModel.loadHintStateForLogo(currentLogoId)

        // 5. جلب الشعار من القائمة وعرضه
        val logo = currentLogosList.find { it._loid == currentLogoId }

        logo?.let {
            currentLogo = it

            val resId = resources.getIdentifier(it.lo_image, "drawable", packageName)
            if (resId != 0) binding.logo.setImageResource(resId)

            if (it.lo_completed == "1") {
                showCompletedLayout(it)
            } else {
                binding.completedLayout.visibility = View.GONE
                binding.leftHints.visibility = View.VISIBLE
                binding.rightHints.visibility = View.VISIBLE
                binding.ballsGrid.visibility = View.VISIBLE

                // إعادة إنشاء الكيبورد والخانات للكلمة الجديدة
                setupKeyboard(it.lo_name ?: "")

                // تطبيق التلميحات المفتوحة سابقاً لهذا الشعار
                applyHideHintIfUnlocked()
                applyRevealedLettersIfUnlocked()
            }
        }
    }

//    private fun switchLogo(newLogoId: Int?) {
//        if (newLogoId != null) {
//            currentLogoId = newLogoId
//        }
//        isWhistlePlayedForCurrentLogo = false
//
//
//        // إعادة تحميل تلميحات الشعار الجديد
//        logoHintViewModel.loadHintStateForLogo(newLogoId)
//
//        // البحث عن الشعار في القائمة المحلية وتحديث الواجهة
//        val logo = currentLogosList.find { it._loid == currentLogoId }
//
//        logo?.let {
//            val resId = resources.getIdentifier(it.lo_image, "drawable", packageName)
//            if (resId != 0) binding.logo.setImageResource(resId)
//
//            if (it.lo_completed == "1") {
//                showCompletedLayout(it)
//            } else {
//                binding.completedLayout.visibility = View.GONE
//                binding.leftHints.visibility = View.VISIBLE
//                binding.rightHints.visibility = View.VISIBLE
//                binding.ballsGrid.visibility = View.VISIBLE
//                playWhistleAnimationAndStartGame(it)
//            }
//        }
//    }

    private fun updateActivityForNewLogo(newLogoId: Int) {
        currentLogoId = newLogoId
        isWhistlePlayedForCurrentLogo = false
        logoHintViewModel.loadHintStateForLogo(currentLogoId)
        logoViewModel.loadLogosForLevel(currentLevelId)
    }

    // دالة للتحقق مما إذا كان الصوت مفعل من الإعدادات
    private fun isSoundEnabled(): Boolean {
        val prefs = getSharedPreferences("game_settings", Context.MODE_PRIVATE)
        return prefs.getBoolean("sound_effects", true)
    }

    // دالة موحدة لتشغيل الأصوات مع التحقق التلقائي
    private fun playSound(soundResId: Int) {
        if (!isSoundEnabled()) return
        try {
            val mediaPlayer = MediaPlayer.create(this, soundResId)
            mediaPlayer?.start()
            mediaPlayer?.setOnCompletionListener { mp -> mp.release() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


}
//findAvailablePositionOfLetter
//revealLetterAtSlot و revealLetterAtSlot2
//generateShuffledLetters
//private fun observeGameStates() {
//
//    lifecycleScope.launch {
//        repeatOnLifecycle(Lifecycle.State.STARTED) {
//            hintViewModel.currentHints.collect { hintsCount ->
//                updateHeaderHintCounter(hintsCount)
//            }
//        }
//    }
//
//    lifecycleScope.launch {
//        repeatOnLifecycle(Lifecycle.State.STARTED) {
//            logoViewModel.logos.collect { logosList ->
//                currentLogo = logosList.find { it._loid == currentLogoId }
//                currentLogo?.let { logo ->
//                    val resId = resources.getIdentifier(logo.lo_image, "drawable", packageName)
//                    if (resId != 0) binding.logo.setImageResource(resId)
//
//                    // 🟢 عرض السؤال دائماً
//                    binding.questionText.text = logo.lo_info.takeIf { !it.isNullOrBlank() } ?: "من هو هذا اللاعب/الفريق؟"
//
//                    if (logo.lo_completed == "1") {
//                        showCompletedLayout(logo)
//                    } else {
//                        // 🟢 تم إزالة binding.completedLayout.visibility = View.GONE لتبقى العناصر ظاهرة دائماً
//                        if (!isWhistlePlayedForCurrentLogo) {
//                            playWhistleAnimationAndStartGame(logo)
//                        }
//                    }
//                }
//            }
//        }
//    }
//
//    lifecycleScope.launch {
//        repeatOnLifecycle(Lifecycle.State.STARTED) {
//            logoHintViewModel.currentLogoHintState.collect { hintEntity ->
//                if (hintEntity != null) {
//                    if (hintEntity.hide == 1) {
//                        updateHideButtonState(true)
//                        applyHideHintIfUnlocked()
//                    } else {
//                        updateHideButtonState(false)
//                    }
//
//                    val letterMask = hintEntity.letter ?: 0
//                    if (letterMask > 0) {
//                        updateLetterButtonState(true)
//                    } else {
//                        updateLetterButtonState(false)
//                    }
//
//                    updateLetter2ButtonState()
//
//                    if (hintEntity.player == 1) {
//                        updatePlayerButtonState(true)
//                    } else {
//                        updatePlayerButtonState(false)
//                    }
//
//                    applyRevealedLettersIfUnlocked()
//                }
//            }
//        }
//    }
//}