(function () {
  var DAYS = ['понедельник', 'вторник', 'среда', 'четверг', 'пятница', 'суббота'];
  var TIME = /(\d{1,2}):(\d{2})\s*[–—-]\s*(\d{1,2}):(\d{2})/;
  var CLASS = /^\d{1,2}\s*["«“]?\s*[А-ЯЁа-яё]\s*["»”]?$/;
  function text(el) { return (el.innerText || '').trim(); }
  function className(table) {
    for (var node = table; node && node !== document.body; node = node.parentElement) {
      for (var p = node.previousElementSibling; p; p = p.previousElementSibling) {
        if (p.tagName === 'TABLE') return '';
        if (CLASS.test(text(p))) return text(p);
      }
    }
    return '';
  }
  var result = [];
  Array.prototype.forEach.call(document.querySelectorAll('table'), function (table) {
    var rows = Array.prototype.slice.call(table.rows);
    var columns = {}, header = -1;
    rows.some(function (row, r) {
      Array.prototype.forEach.call(row.cells, function (cell, c) {
        var day = DAYS.indexOf(text(cell).toLowerCase());
        if (day >= 0) { columns[c] = day + 1; header = r; }
      });
      return header >= 0;
    });
    if (header < 0) return;
    var lessons = [], previous = 7 * 60 + 45;
    rows.slice(header + 1).forEach(function (row) {
      var found = [], rowStart = null, rowEnd = null;
      Array.prototype.forEach.call(row.cells, function (cell, c) {
        if (!columns[c]) return;
        var start = null, end = null, last = null;
        text(cell).split('\n').forEach(function (line) {
          line = line.trim();
          if (!line || /^[—–-]+$/.test(line)) return;
          var t = line.match(TIME);
          if (t) {
            start = t[1] * 60 + +t[2]; end = t[3] * 60 + +t[4];
            if (rowStart === null) { rowStart = start; rowEnd = end; }
          } else if (line.charAt(0) === '(') {
            if (last) last.group = line.replace(/^\(|\)$/g, '');
          } else {
            last = { day: columns[c], start: start, end: end, title: line, group: '' };
            found.push(last);
          }
        });
      });
      if (!found.length) return;
      // у некоторых уроков время не подписано: берём из строки или от предыдущей
      var s = rowStart === null ? previous + 15 : rowStart;
      var e = rowEnd === null ? s + 45 : rowEnd;
      found.forEach(function (l) {
        if (l.start === null) { l.start = s; l.end = e; }
        lessons.push(l);
      });
      previous = e;
    });
    if (lessons.length) result.push({ name: className(table), lessons: lessons });
  });
  return result;
})();
