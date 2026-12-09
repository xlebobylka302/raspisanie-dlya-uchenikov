(function () {
  var DAYS = ['понедельник', 'вторник', 'среда', 'четверг', 'пятница', 'суббота'];
  var MONTH = '(?:января|февраля|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря)';
  // месяц у первой даты есть только когда неделя на стыке месяцев
  var WEEK = new RegExp('\\d{1,2}(?:\\s+' + MONTH + ')?\\s*[–—-]\\s*\\d{1,2}\\s+' + MONTH, 'i');
  function text(el) { return el ? (el.innerText || '').trim() : ''; }
  var week = (text(document.body).match(WEEK) || [''])[0];
  var rows = [], seen = {};
  Array.prototype.forEach.call(document.querySelectorAll('table'), function (table) {
    if (!table.getClientRects().length) return;
    var day = 0, hw = -1, mark = -1;
    Array.prototype.forEach.call(table.rows, function (row) {
      var cells = Array.prototype.map.call(row.cells, text);
      if (!cells.length) return;
      var name = DAYS.indexOf(cells[0].split(',')[0].trim().toLowerCase());
      if (name >= 0) {
        day = name + 1;
        cells.forEach(function (c, i) {
          if (/^домашнее/i.test(c)) hw = i;
          if (/^отметка/i.test(c)) mark = i;
        });
        return;
      }
      var lesson = cells[0].match(/^(\d{1,2})\.\s*([\s\S]+)$/);
      if (!day || hw < 0 || mark < 0 || !lesson) return;
      if (seen[day + '|' + lesson[1]]) return;
      seen[day + '|' + lesson[1]] = true;
      rows.push({
        day: day, number: +lesson[1], title: lesson[2].trim(),
        homework: (cells[hw] || '').replace(/\s*\n\s*/g, ' '),
        mark: cells[mark] || ''
      });
    });
  });
  var links = [], linkSet = {};
  var navigationHint = /недел|week|предыдущ|следующ|впер[её]д|назад|далее|раньше|позже/i;
  Array.prototype.forEach.call(document.querySelectorAll('a[href]'), function (anchor) {
    var url;
    try { url = new URL(anchor.href, location.href); } catch (_) { return; }
    if (url.origin !== location.origin || !/^\/pupil\//i.test(url.pathname)) return;
    if (url.href.split('#')[0] === location.href.split('#')[0]) return;

    var label = [
      text(anchor), anchor.getAttribute('aria-label') || '',
      anchor.getAttribute('title') || '', anchor.getAttribute('rel') || ''
    ].join(' ');
    var samePath = url.pathname === location.pathname;
    var differentQuery = url.search !== location.search;
    var queryHasWeek = /week|date|period|from|to|page/i.test(url.search);
    var arrow = /^[‹«←→›»<>]+$/.test(label.trim());
    if (navigationHint.test(label) || WEEK.test(label) || queryHasWeek ||
        (samePath && differentQuery && (arrow || anchor.closest('nav, [class*="week"], [class*="pagination"]')))) {
      if (!linkSet[url.href]) {
        linkSet[url.href] = true;
        links.push(url.href);
      }
    }
  });
  return { week: week, rows: rows, links: links };
})();
