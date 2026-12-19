import { useCallback, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client';
import ProgressBar from '../components/ProgressBar';

export default function HerFinancialJourneyPage() {
  const [overview, setOverview] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [selectedOption, setSelectedOption] = useState(null);
  const [answer, setAnswer] = useState(null);
  const [answerError, setAnswerError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    setAnswer(null);
    setSelectedOption(null);
    setAnswerError('');
    try {
      const res = await api.get('/journey/overview');
      setOverview(res.data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load your journey'));
      setOverview(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setAnswerError('');
    if (selectedOption === null || !overview?.todayQuiz) return;
    setSubmitting(true);
    try {
      const res = await api.post('/journey/quiz', {
        questionId: overview.todayQuiz.id,
        selectedOptionIndex: selectedOption,
      });
      setAnswer(res.data);
      setOverview((prev) => (prev ? { ...prev, progress: res.data.progress } : prev));
    } catch (err) {
      setAnswerError(extractErrorMessage(err, 'Could not submit your answer'));
    } finally {
      setSubmitting(false);
    }
  };

  const progress = overview?.progress;
  const quiz = overview?.todayQuiz;
  const locked = Boolean(answer) || Boolean(progress?.quizCompletedToday);

  const optionClass = (index) => {
    let classes = 'quiz-option';
    if (selectedOption === index) classes += ' selected';
    if (answer) {
      if (index === answer.correctOptionIndex) classes += ' correct';
      else if (index === selectedOption) classes += ' wrong';
    }
    return classes;
  };

  return (
    <section className="page">
      <div className="page-head">
        <div>
          <h1>Her Financial Journey</h1>
          <p className="muted">
            Build financial confidence one daily question at a time. One quiz each UTC day, +10 XP per correct answer.
          </p>
        </div>
        <div className="badge-row">
          <span className="badge badge-info">Daily quiz</span>
          <span className="badge badge-muted">100 XP per level</span>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {loading && !overview ? (
        <div className="page-loader">Loading your journey…</div>
      ) : (
        overview &&
        progress &&
        quiz && (
          <>
            <div className="journey-grid">
              <div className="card journey-stat">
                <span className="muted small">Current level</span>
                <strong>Level {progress.level}</strong>
                <span className="muted small">{progress.xp} XP earned in total</span>
              </div>
              <div className="card journey-stat">
                <span className="muted small">Level progress</span>
                <strong>{progress.xpIntoLevel} / {progress.xpForNextLevel} XP</strong>
                <ProgressBar value={progress.levelProgressPercent} tone="primary" />
              </div>
              <div className="card journey-stat">
                <span className="muted small">Daily streak</span>
                <strong>
                  {progress.streakDays} day{progress.streakDays === 1 ? '' : 's'}
                </strong>
                <span className="muted small">A wrong answer resets the streak.</span>
              </div>
              <div className="card journey-stat">
                <span className="muted small">Today&apos;s quiz</span>
                <strong>{progress.quizCompletedToday ? 'Completed' : 'Ready'}</strong>
                <span className="muted small">
                  {progress.quizCompletedToday
                    ? 'Come back tomorrow for a new question.'
                    : 'One attempt per UTC day.'}
                </span>
              </div>
            </div>

            <article className="card quiz-card">
              <div className="card-head">
                <div>
                  <span className="badge badge-info">Question of the day</span>
                  <h2>{quiz.prompt}</h2>
                </div>
                <span className="muted small nowrap">{quiz.quizDate}</span>
              </div>

              <form className="quiz-form" onSubmit={handleSubmit}>
                <div className="quiz-options" role="radiogroup" aria-label="Daily quiz options">
                  {quiz.options.map((option, index) => (
                    <button
                      type="button"
                      key={`${quiz.id}-${index}`}
                      role="radio"
                      aria-checked={selectedOption === index}
                      className={optionClass(index)}
                      onClick={() => setSelectedOption(index)}
                      disabled={locked || submitting}
                    >
                      <span className="quiz-option-letter">{String.fromCharCode(65 + index)}</span>
                      <span className="quiz-option-text">{option}</span>
                    </button>
                  ))}
                </div>

                {answerError && <div className="alert alert-error">{answerError}</div>}

                {answer && (
                  <div className={`alert ${answer.correct ? 'alert-success' : 'alert-warning'}`}>
                    <strong>
                      {answer.correct
                        ? `Correct! +${answer.xpEarned} XP`
                        : 'Not quite this time — your streak has reset.'}
                    </strong>
                    <p>{answer.explanation}</p>
                  </div>
                )}

                {!answer && progress.quizCompletedToday && (
                  <div className="alert alert-info">
                    You have already completed today&apos;s quiz. A new question unlocks tomorrow.
                  </div>
                )}

                {!progress.quizCompletedToday && !answer && (
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={selectedOption === null || submitting}
                  >
                    {submitting ? 'Checking…' : 'Submit answer'}
                  </button>
                )}

                {answer && (
                  <p className="muted small">
                    Your answer is locked for today. A new question unlocks tomorrow (UTC).
                  </p>
                )}
              </form>
            </article>

            <article className="card info-card">
              <h3>How the journey works</h3>
              <ol className="steps">
                <li>Each correct daily answer awards 10 XP.</li>
                <li>Every 100 XP moves you up one level.</li>
                <li>Answer on consecutive UTC days to grow your streak; a wrong answer resets it.</li>
                <li>Only one attempt is allowed per UTC day, and questions are drawn from a curated finance question bank.</li>
              </ol>
            </article>
          </>
        )
      )}
    </section>
  );
}
