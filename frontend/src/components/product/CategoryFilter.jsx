export function CategoryFilter({ categories = [], selectedCategory = 'ALL', onSelectCategory }) {
  const options = ['ALL', ...categories];

  return (
    <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Filter by category">
      {options.map((category) => {
        const isSelected = selectedCategory === category;
        const label = category === 'ALL' ? 'All Products' : category;
        return (
          <button
            key={category}
            type="button"
            onClick={() => onSelectCategory(category)}
            aria-pressed={isSelected}
            className={`rounded-full px-3.5 py-1.5 text-sm font-medium transition ${
              isSelected
                ? 'bg-brand-600 text-white shadow-sm'
                : 'border border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50 hover:text-slate-900'
            }`}
          >
            {label}
          </button>
        );
      })}
    </div>
  );
}

export default CategoryFilter;
