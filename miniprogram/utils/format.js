// 展示层格式化：只处理"怎么显示"，不存数据

var STATUS_CLASS = {
  '公盘': 'pill',
  '待确认': 'pill warn',
  '私盘': 'pill gray',
  '淘宝池': 'pill done',
  '已售': 'pill done',
  '暂不推荐': 'pill gray'
};

function money(v) {
  return (v || v === 0) && v !== '' ? v + ' 万' : '—';
}

function areaText(v) {
  return v ? v + ' ㎡' : '—';
}

function layoutText(v) {
  if (!v || !v.rooms) return '—';
  return v.rooms + '室' + (v.halls || 0) + '厅' + (v.baths ? v.baths + '卫' : '');
}

function floorText(v) {
  if (!v || (!v.floor && !v.floorTotal)) return '—';
  return (v.floor || '?') + '/' + (v.floorTotal || '?') + ' 层';
}

function locText(v) {
  var parts = [];
  if (v.communityName) parts.push(v.communityName);
  if (v.building) parts.push(v.building);
  if (v.unit) parts.push(v.unit);
  if (v.roomNo) parts.push(v.roomNo);
  return parts.length ? parts.join(' ') : '未命名房源';
}

function statusClass(s) {
  return STATUS_CLASS[s] || 'pill gray';
}

function priceText(v) {
  if (!v) return '—';
  if (v.dealType === '出租') return v.rentPrice ? v.rentPrice + ' 元/月' : '—';
  return v.salePrice ? v.salePrice + ' 万' : '—';
}

module.exports = {
  money: money,
  areaText: areaText,
  layoutText: layoutText,
  floorText: floorText,
  locText: locText,
  statusClass: statusClass,
  priceText: priceText
};
