/* 低库存预警页：多选商品批量入库 */
(function () {
    'use strict';
    var form = document.getElementById('batchInboundForm');
    if (!form) {
        return;
    }
    var selectAll = document.getElementById('selectAllWarnings');
    var checks = Array.prototype.slice.call(document.querySelectorAll('.warning-check'));
    var submitBtn = document.getElementById('batchInboundBtn');
    var info = document.getElementById('batchSelectedInfo');

    function checkedCount() {
        return checks.filter(function (c) { return c.checked; }).length;
    }

    function update() {
        var count = checkedCount();
        if (submitBtn) {
            submitBtn.disabled = count === 0;
        }
        if (info) {
            info.textContent = count > 0
                ? '已选中 ' + count + ' 种预警商品，将自动带入各自缺额数量与参考单价'
                : '请勾选需要补货的商品';
        }
        if (selectAll) {
            selectAll.checked = checks.length > 0 && count === checks.length;
            selectAll.indeterminate = count > 0 && count < checks.length;
        }
    }

    if (selectAll) {
        selectAll.addEventListener('change', function () {
            checks.forEach(function (c) { c.checked = selectAll.checked; });
            update();
        });
    }
    checks.forEach(function (c) {
        c.addEventListener('change', update);
    });
    form.addEventListener('submit', function (e) {
        if (checkedCount() === 0) {
            e.preventDefault();
        }
    });
    update();
})();
