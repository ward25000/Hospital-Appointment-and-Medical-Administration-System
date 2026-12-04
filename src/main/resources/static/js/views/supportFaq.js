import { api, getErrorMessage } from '../api.js';
import { t } from '../i18n.js';
import {
  esc, loadingState, emptyState, errorState, toast, confirmDialog,
} from '../ui.js';

function entryMarkup(entry, isAdmin) {
  return `
    <article class="card">
      <div class="card-header">
        <div class="card-title">${esc(entry.question)}</div>
        ${isAdmin ? `
          <div class="support-reply-footer">
            <button type="button" class="btn btn-secondary btn-sm" data-edit="${entry.id}">${t('Изменить')}</button>
            <button type="button" class="btn btn-danger-soft btn-sm" data-delete="${entry.id}">${t('Удалить')}</button>
          </div>` : ''}
      </div>
      <div class="card-body support-faq-answer">${esc(entry.answer).replaceAll('\n', '<br>')}</div>
    </article>`;
}

export async function render(root, { user }) {
  const isAdmin = user.role === 'ADMIN';
  root.innerHTML = `
    ${isAdmin ? `
      <section class="card support-create-card">
        <div class="card-header"><div class="card-title" data-form-title>${t('Добавить вопрос')}</div></div>
        <form class="support-faq-form" data-faq-form>
          <label class="field">
            <span class="field-label">${t('Вопрос')}</span>
            <input class="input" name="question" maxlength="300" required>
          </label>
          <label class="field">
            <span class="field-label">${t('Ответ-инструкция')}</span>
            <textarea class="textarea" name="answer" rows="4" maxlength="4000" required></textarea>
          </label>
          <div class="support-reply-footer">
            <span class="form-alert hidden" data-faq-error></span>
            <button class="btn btn-secondary hidden" type="button" data-cancel-edit>${t('Отмена')}</button>
            <button class="btn btn-primary" type="submit" data-save>${t('Добавить')}</button>
          </div>
        </form>
      </section>` : ''}
    <section class="support-faq-list" data-faq-list>${loadingState(t('Загружаем FAQ…'))}</section>`;

  const list = root.querySelector('[data-faq-list]');
  const form = root.querySelector('[data-faq-form]');
  const formTitle = root.querySelector('[data-form-title]');
  let editingId = null;
  let entries = [];

  async function loadEntries() {
    try {
      entries = await api.support.faq.list();
      list.innerHTML = entries.length
        ? entries.map((entry) => entryMarkup(entry, isAdmin)).join('')
        : emptyState({ iconName: 'support', title: t('Вопросов пока нет'), text: t('Часто задаваемые вопросы появятся здесь.') });
      list.querySelectorAll('[data-edit]').forEach((button) => {
        button.addEventListener('click', () => editEntry(Number(button.dataset.edit)));
      });
      list.querySelectorAll('[data-delete]').forEach((button) => {
        button.addEventListener('click', () => deleteEntry(Number(button.dataset.delete)));
      });
    } catch (error) {
      list.innerHTML = errorState(getErrorMessage(error));
      list.querySelector('[data-retry]')?.addEventListener('click', loadEntries);
    }
  }

  function editEntry(id) {
    const entry = entries.find((item) => item.id === id);
    if (!entry || !form) return;
    editingId = id;
    form.elements.namedItem('question').value = entry.question;
    form.elements.namedItem('answer').value = entry.answer;
    formTitle.textContent = t('Изменить вопрос');
    form.querySelector('[data-save]').textContent = t('Сохранить');
    form.querySelector('[data-cancel-edit]').classList.remove('hidden');
    form.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  function resetForm() {
    editingId = null;
    form.reset();
    formTitle.textContent = t('Добавить вопрос');
    form.querySelector('[data-save]').textContent = t('Добавить');
    form.querySelector('[data-cancel-edit]').classList.add('hidden');
    form.querySelector('[data-faq-error]').classList.add('hidden');
  }

  async function deleteEntry(id) {
    const confirmed = await confirmDialog({
      title: t('Удалить вопрос?'),
      message: t('Вопрос и ответ будут удалены.'),
      confirmText: t('Удалить'),
      cancelText: t('Отмена'),
    });
    if (!confirmed) return;
    try {
      await api.support.faq.remove(id);
      if (editingId === id) resetForm();
      toast(t('Вопрос удалён'), 'success');
      await loadEntries();
    } catch (error) {
      toast(getErrorMessage(error), 'error', t('Не удалось удалить вопрос'));
    }
  }

  form?.querySelector('[data-cancel-edit]').addEventListener('click', resetForm);
  form?.addEventListener('submit', async (event) => {
    event.preventDefault();
    const error = form.querySelector('[data-faq-error]');
    const submit = form.querySelector('[data-save]');
    error.classList.add('hidden');
    submit.disabled = true;
    const data = {
      question: form.elements.namedItem('question').value.trim(),
      answer: form.elements.namedItem('answer').value.trim(),
    };
    try {
      if (editingId) await api.support.faq.update(editingId, data);
      else await api.support.faq.create(data);
      toast(t(editingId ? 'Изменения сохранены' : 'Вопрос добавлен'), 'success');
      resetForm();
      await loadEntries();
    } catch (requestError) {
      error.textContent = getErrorMessage(requestError);
      error.classList.remove('hidden');
    } finally {
      submit.disabled = false;
    }
  });

  await loadEntries();
}
