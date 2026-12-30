// Resolve translated labels once per opening, never call the bridge per keystroke.
function openSettingsSearch() {
  const modal = document.getElementById('settings-search');
  const input = modal.querySelector('input');
  const list = modal.querySelector('.search-results');
  let entries = [
    ['Что нового', 'release', 'обновление версия 4.1.0'],
    ['Экспорт и импорт настроек', 'settingsBackup', 'копия восстановить перенос файл telegram backup restore'],
    ['Дизайн','design','внешний вид стиль и чаты оформление интерфейс эффекты design appearance'],
    ['Иконка приложения','hub:openIconsBtn','значок аватар логотип icon'],
    ['Material 3 Expressive','hub:uiStyleGrid','glassmorphism пузыри стекло м3 темы'],
    ['Оформление M3 в окнах Telegram','hub:m3','дизайн м3 чаты'],
    ['Следовать теме телефона','hub:system','система светлая темная'],
    ['Цвета как в Android (Material You)','hub:auto','динамический акцент'],
    ['Стекло в меню мода','hub:glass','прозрачность glassmorphism'],
    ['Темы Telegram','hub:themes'],
    ['Шрифт интерфейса','hub:font','ttf otf ttc выбрать шрифт из файлов текст сбросить стандартный font'],
    ['Цвет акцента','hub:accentChips','тема палитра акцент'],
    ['Фон','hub:bgChips','цвет тема'],
    ['Показывать снег','hub:snow','падающий снег снежинки snow эффекты'],
    ['Снег на чатах','hub:accumulate','сугробы накопление'],
    ['FPS снега','hub:fps','снег фпс частота кадров плавность snow fps 30 60 90 120 144'],
    ['Скорость снега','hub:speed'],['Размер снежинок','hub:size','снег'],
    ['Интенсивность снега','hub:density','количество снежинок'],
    ['Показывать гирлянду','hub:lights','гирлянда огоньки garland'],
    ['Цвета лампочек','hub:bulbs','гирлянда палитра классика монохром'],
    ['Анимация гирлянды','hub:animation','гирлянда волна искры дыхание'],
    ['Повесить гирлянду','hub:hang','гирлянда натяжение провисание закрепить произвольно'],
    ['Включить размытие','hub:motion','блюр при движении blur'],
    ['Список чатов','hub:list','размытие'],['Внутри чатов','hub:chats','размытие'],
    ['Сила размытия','hub:blur'],
    ['Палитра','hub:paletteCard','свои цвета сообщений'],
    ['Сбросить все свои цвета','hub:resetPaletteBtn','палитра'],
    ['Нижняя панель','hub:tabs0','навигация вкладки сегменты material 3'],
    ['Стеклянные карточки','hub:tabs1','вкладки стекло'],
    ['Стандартная панель Telegram','hub:tabs2','вкладки'],
    ['Размер панели','hub:panel','компактная обычная крупная'],
    ['Кнопки вместо слайдера','hub:buttons','входящие звонки видеозвонок ответить отклонить'],
    ['Расположение уведомлений','hub:notifSeg','снизу сверху уведомления награды печатает'],
    ['Даты в профилях','hub:datesPage','показатель даты подписался зашел общие чаты каналы личные'],
    ['Секунды везде','hub:seconds','время'],
    ['Инвентарь','inventory','мой инвентарь закрепленные бейджи награды значки скрыть поле профиль'],
    ['Политика конфиденциальности','privacy','данные сервер аккаунт подключение'],
    ['Канал Telegyou','channel','обновления новости'],['Чат Telegyou','chat','общение'],
    ['История изменений','security','редактирование измененные сообщения'],
    ['Сообщения об удалённых и изменённых','archive_settings','уведомления исключения архив'],
    ['Выбрать чаты','archive_settings','архив уведомлять группы каналы исключения'],
    ['Стрики', 'streaks', 'самолет серия восстановить статистика'],
    ['Уведомления', 'notifications', 'оповещения'],
    ['Удалённые', 1, 'сохранять сгорающие'],
    ['Режим призрака', 'ghost', 'онлайн истории чтение невидимка печатает анонимные истории не отмечать прочитанным скрыть статус в сети'],
    ['Вид удалённых', 'deletedView', 'прозрачность пометка'],
    ['Архив', 3, 'поиск сообщения удаленные измененные файлы чаты группы каналы'],
    ['Настройки архива', 'archive_settings', 'исключения что сохранять в архив о чем уведомлять всегда уведомлять из этих чатов только удаленные только измененные личные чаты группы каналы'],
    ['Защита', 'security', 'безопасность пароль пин код'],
    ['Обновления Telegyou','updateOptions','проверить обновления автопроверка скачать APK обновить версию'],
    ['Ускорение загрузки','downloads','данные и память скачать видео файлы скорость интернет автоматический стандартный ускоренный только wi-fi wifi загрузка downloads'],
    ['Прокси', 'proxy', 'бесплатный подключение автоподбор сервер'],
    ['Плагины', 'plugins','каталог установка менеджер exteragram безопасный режим'], ['Баннер', 'banner', 'профиль картинка фото видео'],
    ['Язык', 'language', 'перевод'], ['Печать', 'typing', 'кто печатает уведомления недавние история клавиатура набор'],
    ['Голосовые', 'voice', 'голос аудио расшифровка спрашивать всегда telegram telegyou бесплатно'], ['Питомец', 'pet','характер имя настроение фон сервис погладить покормить постоянное уведомление настройки оптимизации батареи'],
    ['Задания', 'quests', 'квесты прогресс награды обновить подключить аккаунт привязка код сервер']
  ];
  // Additional rows generated from the shipped controls during packaging.
  /* hub-search-index */
  if (!telegyouHasPlugins()) entries=entries.filter(entry=>entry[1]!=='plugins');
  if (state.isOwner) entries.push(['Значки', 'badges']);
  const normalize = text => String(text).toLowerCase().replace(/ё/g,'е').replace(/м3/g,'m3').replace(/[«»…·—–]/g," ").replace(/[^a-z0-9а-яіїєґ\u00c0-\uffff]+/gi,' ').trim();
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
      if (route.startsWith('flag:')) {
        const key=route.slice(5);
        switchTab(1);
        if (key.startsWith('no_')) {state.subView='ghost';render();}
        const row=document.querySelector('[data-flag="'+key+'"]');
        if (row) row.scrollIntoView({block:'center'});
        return;
      }
      nativeOpen(route);
    };
    return {button, key: normalize([title, button.textContent, tags].join(' '))};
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

