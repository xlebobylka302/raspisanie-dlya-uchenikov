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
  return { week: week, rows: rows };
})();
