import { api, getErrorMessage } from '../api.js';
import { t } from '../i18n.js';
import {
  icon, esc, formatDateTime, loadingState, emptyState, errorState, toast, confirmDialog,
} from '../ui.js';

function ticketRow(ticket, user, selectedId) {
  const isAdmin = user.role === 'ADMIN';
  return `
    <div class="support-ticket-row">
      <button type="button" class="support-ticket${ticket.id === selectedId ? ' is-selected' : ''}" data-ticket-id="${ticket.id}">
        <span class="support-ticket-title">${esc(ticket.subject)}</span>
        ${isAdmin ? `<span class="support-ticket-owner">${esc(ticket.ownerName)} · ${esc(ticket.ownerRole)}</span>` : ''}
        <span class="support-ticket-meta">${formatDateTime(ticket.lastMessageAt)} · ${t('Сообщений: {0}', [ticket.messageCount])}</span>
      </button>
      <button type="button" class="icon-action danger support-ticket-delete" data-delete-ticket="${ticket.id}"
        title="${t('Удалить обращение')}" aria-label="${t('Удалить обращение')}">${icon('trash')}</button>
    </div>`;
}

function conversationMarkup(ticket, user) {
  const messages = ticket.messages.map((message) => `
    <article class="support-message${message.senderId === user.id ? ' is-own' : ''}">
      <div class="support-message-meta">
        <strong>${esc(message.senderName)}</strong>
        <span>${esc(message.senderRole)} · ${formatDateTime(message.createdAt)}</span>
      </div>
      <p>${esc(message.content).replaceAll('\n', '<br>')}</p>
      ${(message.attachments || []).length ? `
        <div class="support-attachments">
          ${message.attachments.map((file) => `
            <a class="support-attachment" href="${esc(file.downloadUrl)}" target="_blank" rel="noopener">
              <img src="${esc(file.downloadUrl)}" alt="${esc(file.fileName)}" loading="lazy">
              <span>${esc(file.fileName)}</span>
            </a>`).join('')}
        </div>` : ''}
    </article>`).join('');
  return `
    <div class="card-header support-conversation-header">
      <div>
        <div class="card-title">${esc(ticket.subject)}</div>
        ${user.role === 'ADMIN' ? `<div class="card-subtitle">${esc(ticket.ownerName)} · ${esc(ticket.ownerRole)}</div>` : ''}
      </div>
    </div>
    <div class="support-messages">${messages}</div>
    <form class="support-reply" data-reply-form>
      <label class="field">
        <span class="field-label">${t('Ваш ответ')}</span>
        <textarea class="textarea" name="message" rows="3" maxlength="4000" required placeholder="${t('Введите сообщение')}"></textarea>
      </label>
      <div class="support-reply-footer">
        <span class="form-alert hidden" data-reply-error></span>
        <button class="btn btn-primary" type="submit">${t('Отправить')}</button>
      </div>
    </form>`;
}

export async function render(root, { user }) {
  const canCreate = user.role !== 'ADMIN';
  root.innerHTML = `
    ${canCreate ? `
      <section class="card support-create-card">
        <div class="card-header">
          <div>
            <div class="card-title">${t('Новое обращение')}</div>
            <div class="card-subtitle">${t('Опишите проблему — ответ появится в чате этого обращения.')}</div>
          </div>
        </div>
        <form class="support-create-form" data-create-form>
          <label class="field">
            <span class="field-label">${t('Тема обращения')}</span>
            <input class="input" name="subject" maxlength="160" required>
          </label>
          <label class="field">
            <span class="field-label">${t('Описание проблемы')}</span>
            <textarea class="textarea" name="message" rows="3" maxlength="4000" required></textarea>
          </label>
          <label class="field">
            <span class="field-label">${t('Прикрепить изображения')}</span>
            <input class="input" type="file" name="files" accept="image/png,image/jpeg,.png,.jpg,.jpeg" multiple>
            <span class="hint">${t('PNG или JPEG, до 5 файлов по 5 МБ каждый.')}</span>
          </label>
          <div class="support-reply-footer">
            <span class="form-alert hidden" data-create-error></span>
            <button class="btn btn-primary" type="submit">${t('Отправить обращение')}</button>
          </div>
        </form>
      </section>` : ''}
    <div class="support-layout">
      <section class="card support-ticket-panel">
        <div class="card-header"><div class="card-title">${t('История обращений')}</div></div>
        <div class="support-ticket-list" data-ticket-list>${loadingState(t('Загружаем обращения…'))}</div>
      </section>
      <section class="card support-conversation" data-conversation>
        ${emptyState({ iconName: 'support', title: t('Выберите обращение'), text: t('Переписка с технической поддержкой появится здесь.') })}
      </section>
    </div>`;

  const ticketList = root.querySelector('[data-ticket-list]');
  const conversation = root.querySelector('[data-conversation]');
  let selectedId = null;

  async function openTicket(id) {
    try {
      const ticket = await api.support.get(id);
      selectedId = ticket.id;
      conversation.innerHTML = conversationMarkup(ticket, user);
      ticketList.querySelectorAll('[data-ticket-id]').forEach((item) => {
        item.classList.toggle('is-selected', Number(item.dataset.ticketId) === selectedId);
      });
      conversation.querySelector('[data-reply-form]').addEventListener('submit', async (event) => {
        event.preventDefault();
        const form = event.currentTarget;
        const submit = form.querySelector('[type="submit"]');
        const error = form.querySelector('[data-reply-error]');
        error.classList.add('hidden');
        submit.disabled = true;
        try {
          const result = await api.support.sendMessage(id, formValue(form, 'message'));
          conversation.innerHTML = conversationMarkup(result, user);
          await loadTickets(result.id);
        } catch (requestError) {
          error.textContent = getErrorMessage(requestError);
          error.classList.remove('hidden');
        } finally {
          submit.disabled = false;
        }
      });
    } catch (error) {
      conversation.innerHTML = errorState(getErrorMessage(error));
      conversation.querySelector('[data-retry]')?.addEventListener('click', () => openTicket(id));
    }
  }

  async function loadTickets(preferredId = selectedId) {
    try {
      const tickets = await api.support.list();
      if (!tickets.length) {
        ticketList.innerHTML = emptyState({
          iconName: 'support',
          title: t('Обращений пока нет'),
          text: canCreate ? t('Создайте обращение, и оно появится в этой истории.') : t('Новые обращения пользователей появятся здесь.'),
        });
        conversation.innerHTML = emptyState({
          iconName: 'support',
          title: t('Выберите обращение'),
          text: t('Переписка с технической поддержкой появится здесь.'),
        });
        return;
      }
      const chosenId = tickets.some((ticket) => ticket.id === preferredId) ? preferredId : tickets[0].id;
      selectedId = chosenId;
      ticketList.innerHTML = tickets.map((ticket) => ticketRow(ticket, user, selectedId)).join('');
      ticketList.querySelectorAll('[data-ticket-id]').forEach((button) => {
        button.addEventListener('click', () => openTicket(Number(button.dataset.ticketId)));
      });
      ticketList.querySelectorAll('[data-delete-ticket]').forEach((button) => {
        button.addEventListener('click', () => removeTicket(Number(button.dataset.deleteTicket)));
      });
      await openTicket(chosenId);
    } catch (error) {
      ticketList.innerHTML = errorState(getErrorMessage(error));
      ticketList.querySelector('[data-retry]')?.addEventListener('click', () => loadTickets());
    }
  }

  async function removeTicket(id) {
    const confirmed = await confirmDialog({
      title: t('Удалить обращение?'),
      message: t('Обращение, переписка и прикреплённые файлы будут удалены без возможности восстановления.'),
      confirmText: t('Удалить обращение'),
      cancelText: t('Отмена'),
    });
    if (!confirmed) return;

    try {
      await api.support.remove(id);
      if (selectedId === id) selectedId = null;
      toast(t('Обращение удалено'), 'success');
      await loadTickets();
    } catch (error) {
      toast(getErrorMessage(error), 'error', t('Не удалось удалить обращение'));
    }
  }

  root.querySelector('[data-create-form]')?.addEventListener('submit', async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const submit = form.querySelector('[type="submit"]');
    const error = form.querySelector('[data-create-error]');
    error.classList.add('hidden');
    submit.disabled = true;
    try {
      const result = await api.support.create({
        subject: formValue(form, 'subject'),
        message: formValue(form, 'message'),
        files: [...form.elements.namedItem('files').files],
      });
      form.reset();
      toast(t('Обращение отправлено'));
      await loadTickets(result.id);
    } catch (requestError) {
      error.textContent = getErrorMessage(requestError);
      error.classList.remove('hidden');
    } finally {
      submit.disabled = false;
    }
  });

  await loadTickets();
}

function formValue(form, name) {
  return form.elements.namedItem(name).value.trim();
}
