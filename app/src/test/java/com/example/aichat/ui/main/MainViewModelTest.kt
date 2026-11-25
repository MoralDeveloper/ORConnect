package com.example.aichat.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class MainViewModelTest {

    private val viewModel = MainViewModel()

    @Test
    fun initialInputIsEmpty() {
        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun onInputChangeReplacesTheInputText() {
        viewModel.onInputChange("hello")
        assertEquals("hello", viewModel.uiState.value.inputText)

        viewModel.onInputChange("hello there")
        assertEquals("hello there", viewModel.uiState.value.inputText)
    }

    @Test
    fun clearingTheInputEmptiesIt() {
        viewModel.onInputChange("hello")
        viewModel.onInputChange("")

        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun subtitleSeedIsPickedWhenTheViewModelIsCreated() {
        val seededViewModel = MainViewModel(Random(42))

        assertEquals(Random(42).nextInt(), seededViewModel.uiState.value.subtitleSeed)
    }

    @Test
    fun inputChangesKeepTheSubtitleSeed() {
        val seededViewModel = MainViewModel(Random(42))
        val seed = seededViewModel.uiState.value.subtitleSeed

        seededViewModel.onInputChange("hello")

        assertEquals(seed, seededViewModel.uiState.value.subtitleSeed)
    }
}
