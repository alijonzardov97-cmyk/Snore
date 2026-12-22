package app.snore

import kotlinx.coroutines.flow.MutableStateFlow

/** Общее состояние между сервисом и UI (всё в одном процессе). */
object SnoreState {
    val running = MutableStateFlow(false)
    /** Последняя оценка класса "Snoring", 0..1. */
    val score = MutableStateFlow(0f)
    /** Событий в текущей серии. */
    val eventsInSeries = MutableStateFlow(0)
    /** Сколько раз сработала вибрация за сессию. */
    val triggers = MutableStateFlow(0)
    /** Доля шагов анализа, на которых запускалась нейросеть, 0..1. */
    val nnShare = MutableStateFlow(0f)
    /** Пуков за текущую сессию (если счётчик включён). */
    val farts = MutableStateFlow(0)
    /** Когда начали слушать (SystemClock.elapsedRealtime), 0 - не слушаем. */
    val startedAt = MutableStateFlow(0L)
    val error = MutableStateFlow<String?>(null)
}
