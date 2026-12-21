// Resolve translated labels once per opening, never call the bridge per keystroke.
function openSettingsSearch() {
  const modal = document.getElementById('settings-search');
  const input = modal.querySelector('input');
  const list = modal.querySelector('.search-results');
  const entries = [
    ['Что нового', 'release', 'обновление версия 3.9.4'],
    ['Входящие звонки', 'design', 'предпросмотр звонка видеозвонок видеозвонка экран звонка слайдер ответить отклонить кнопки аудиозвонок'],
    ['Нижняя панель', 'design', 'навигация вкладки кнопки папки дизайн размер панели компактная крупная'],
    ['Шрифт интерфейса', 'appearance', 'ttf otf ttc выбрать шрифт из файлов текст стиль и чаты'],
    ['Стрики', 'streaks', 'самолет серия восстановить статистика'],
    ['Уведомления', 'notifications', 'оповещения'],
    ['Внешний вид', 2, 'иконка значок снег гирлянда фон цвет тема'],
    ['Стиль и чаты', 'appearance', 'настройки интерфейса сообщения пузырьки'],
    ['Удалённые', 1, 'сохранять сгорающие'],
    ['Режим призрака', 'ghost', 'онлайн истории чтение невидимка печатает'],
    ['Вид удалённых', 'deletedView', 'прозрачность пометка'],
    ['Архив', 3, 'поиск сообщения'],
    ['Настройки архива', 'archive_settings', 'исключения'],
    ['Защита', 'security', 'безопасность пароль пин код'],
    ['Прокси', 'proxy', 'подключение'],
    ['Плагины', 'plugins'], ['Баннер', 'banner', 'профиль'],
    ['Язык', 'language', 'перевод'], ['Печать', 'typing', 'клавиатура набор'],
    ['Голосовые', 'voice', 'голос аудио'], ['Питомец', 'pet'],
    ['Задания', 'quests', 'квесты']
  ];
  if (state.isOwner) entries.push(['Значки', 'badges']);
  const normalize = text => text.toLowerCase().replace(/ё/g, 'е');
  const rows = entries.map(([title, route, tags = '']) => {
    const button = document.createElement('button');
    button.type = 'button';
    button.textContent = T(title);
    button.onclick = () => {
      input.blur();
      closeModal('settings-search');
      if (route === 'notifications') return openNotifications();
      if (typeof route === 'number') return switchTab(route);
      if (route === 'ghost' || route === 'deletedView') {
        switchTab(1);
        state.subView = route;
        return render();
      }
      nativeOpen(route);
    };
    const related = title === 'Входящие звонки'
      ? [T('Предпросмотр звонка'), T('Предпросмотр видеозвонка'), T('Кнопки вместо слайдера')]
      : title === 'Нижняя панель' ? [T('Размер панели'), T('Компактная'), T('Крупная')]
      : title === 'Шрифт интерфейса' ? [T('Выбрать шрифт из файлов')] : [];
    return {button, key: normalize([title, button.textContent, tags, ...related].join(' '))};
  });
  const empty = document.createElement('p');
  empty.textContent = T('Ничего не найдено');
  list.replaceChildren(...rows.map(row => row.button), empty);
  input.oninput = () => {
    const words = normalize(input.value.trim()).split(/\s+/);
    for (const row of rows) row.button.hidden = !words.every(w => row.key.includes(w));
    empty.hidden = rows.some(row => !row.button.hidden);
    list.scrollTop = 0;
  };
  input.value = '';
  input.oninput();
  modal.classList.add('open');
  reportChrome();
  input.focus();
}

