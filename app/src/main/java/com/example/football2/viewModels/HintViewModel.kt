package com.example.football2.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.football2.repository.HintRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HintViewModel(private val hintRepository: HintRepository) : ViewModel() {

    private val _currentHints = MutableStateFlow(8) // القيمة الافتراضية 8 مساعدات عند البداية
    val currentHints: StateFlow<Int> = _currentHints.asStateFlow()

    // جلب رصيد المساعدات الفعلي المتوفر للاعب حالياً
    fun loadCurrentHints() {
        viewModelScope.launch {
            _currentHints.value = hintRepository.getCurrentHints()
        }
    }

    // استهلاك وسيلة مساعدة (عند الضغط على زر تلميح)
    fun useHint2() {
        viewModelScope.launch {
            hintRepository.addUsedHint()
            loadCurrentHints() // إعادة تحميل الرصيد المتبقي
        }
    }

    fun useHint(cost: Int = 1) {
        viewModelScope.launch {
            hintRepository.addUsedHint(cost)
            loadCurrentHints() // إعادة تحميل الرصيد المتبقي
        }
    }

    // إضافة رصيد مساعدات إضافي (مكافأة أو شراء)
    fun rewardHints(amount: Int) {
        viewModelScope.launch {
            hintRepository.addTotalHints(amount)
            loadCurrentHints()
        }
    }

    fun addHint(amount: Int = 1) {
        rewardHints(amount)
    }
}