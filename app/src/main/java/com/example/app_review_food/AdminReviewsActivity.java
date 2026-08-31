package com.example.app_review_food;

import android.os.Bundle;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.example.app_review_food.databinding.ActivityAdminReviewsBinding;
import com.example.app_review_food.databinding.ItemAdminReviewBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.text.Normalizer;

public final class AdminReviewsActivity extends HueFoodActivity {
    public static final String EXTRA_PLACE_FILTER = "extra_place_filter";
    private ActivityAdminReviewsBinding binding; private final FirebaseFirestore db=FirebaseFirestore.getInstance();
    private final Map<String,String> restaurants=new HashMap<>(); private final Map<String,String> restaurantTypes=new HashMap<>(); private final Map<String,Profile> users=new HashMap<>();
    private final List<Review> all=new ArrayList<>(), shown=new ArrayList<>(); private Adapter adapter; private String filter="pending", placeFilter="all", searchQuery="";
    @Override protected void onCreate(Bundle state){super.onCreate(state);binding=ActivityAdminReviewsBinding.inflate(getLayoutInflater());setContentView(binding.getRoot());binding.toolbarAdminReviews.setNavigationOnClickListener(v->finish());adapter=new Adapter();binding.rvAdminReviews.setLayoutManager(new LinearLayoutManager(this));binding.rvAdminReviews.setAdapter(adapter);binding.etAdminReviewSearch.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){searchQuery=normalize(s==null?"":s.toString());apply();}public void afterTextChanged(Editable s){}});binding.chipsAdminReviews.setOnCheckedStateChangeListener((g,ids)->{if(ids.isEmpty())return;int id=ids.get(0);filter=id==R.id.chipReviewApproved?"approved":id==R.id.chipReviewRejected?"rejected":"pending";apply();});binding.chipsAdminReviewPlaces.setOnCheckedStateChangeListener((g,ids)->{if(ids.isEmpty())return;int id=ids.get(0);placeFilter=id==R.id.chipReviewPlaceFood?"food":id==R.id.chipReviewPlaceEntertainment?"entertainment":"all";apply();});String requested=getIntent().getStringExtra(EXTRA_PLACE_FILTER);if("entertainment".equals(requested)){placeFilter="entertainment";binding.chipReviewPlaceEntertainment.setChecked(true);binding.toolbarAdminReviews.setTitle(R.string.admin_entertainment_reviews_title);}else if("food".equals(requested)){placeFilter="food";binding.chipReviewPlaceFood.setChecked(true);binding.toolbarAdminReviews.setTitle(R.string.admin_food_reviews_title);}verify();}
    private void verify(){String uid=FirebaseAuth.getInstance().getUid();if(uid==null){finish();return;}setLoading(true);db.collection("users").document(uid).get().addOnSuccessListener(d->{if(!"admin".equals(d.getString("role"))||"disabled".equals(d.getString("accountStatus"))){finish();return;}loadLookups();}).addOnFailureListener(e->finish());}
    private void loadLookups(){db.collection("users").get().addOnSuccessListener(s->{users.clear();for(DocumentSnapshot d:s)users.put(d.getId(),new Profile(d.getString("displayName"),d.getString("avatarUrl")));db.collection("Restaurants").get().addOnSuccessListener(rs->{restaurants.clear();restaurantTypes.clear();for(DocumentSnapshot d:rs){restaurants.put(d.getId(),d.getString("name"));restaurantTypes.put(d.getId(),"food");}db.collection("entertainments").get().addOnSuccessListener(es->{for(DocumentSnapshot d:es){restaurants.put(d.getId(),d.getString("name"));restaurantTypes.put(d.getId(),"entertainment");}load();}).addOnFailureListener(e->load());}).addOnFailureListener(e->load());}).addOnFailureListener(e->load());}
    private void load(){setLoading(true);db.collection("reviews").get().addOnSuccessListener(s->{all.clear();for(DocumentSnapshot d:s){Review r=new Review(d);if(r.restaurantId!=null)all.add(r);}all.sort((a,b)->a.createdAt==null?1:b.createdAt==null?-1:b.createdAt.compareTo(a.createdAt));setLoading(false);apply();}).addOnFailureListener(e->{setLoading(false);failed();});}
    private void apply(){shown.clear();for(Review r:all)if(filter.equals(r.status)&&("all".equals(placeFilter)||placeFilter.equals(value(restaurantTypes.get(r.restaurantId),"food")))&&matchesSearch(r))shown.add(r);adapter.notifyDataSetChanged();binding.tvAdminReviewsEmpty.setVisibility(shown.isEmpty()?View.VISIBLE:View.GONE);}
    private boolean matchesSearch(Review review){if(searchQuery.isEmpty())return true;Profile profile=users.get(review.userId);String values=value(profile==null?null:profile.name,"")+" "+value(review.content,"")+" "+value(restaurants.get(review.restaurantId),"")+" "+value(review.userId,"");return normalize(values).contains(searchQuery);}
    private static String normalize(String value){return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();}
    private void approve(Review r){update(r,"approved",null);} private void reject(Review r){EditText input=new EditText(this);input.setHint(R.string.admin_review_rejection_hint);input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);new MaterialAlertDialogBuilder(this).setTitle(R.string.admin_review_reject).setView(input).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.admin_review_reject,(d,w)->update(r,"rejected",input.getText()==null?"":input.getText().toString().trim())).show();}
    private void update(Review r,String status,String note){setLoading(true);Map<String,Object> data=new HashMap<>();data.put("status",status);data.put("updatedAt",FieldValue.serverTimestamp());data.put("moderationNote",note==null||note.isEmpty()?FieldValue.delete():note);db.collection("reviews").document(r.id).update(data).addOnSuccessListener(v->recalculate(r.targetType,r.restaurantId)).addOnFailureListener(e->{setLoading(false);failed();});}
    private void delete(Review r){new MaterialAlertDialogBuilder(this).setMessage(R.string.admin_review_delete_confirm).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.delete,(d,w)->{setLoading(true);db.collection("reviews").document(r.id).delete().addOnSuccessListener(v->recalculate(r.targetType,r.restaurantId)).addOnFailureListener(e->{setLoading(false);failed();});}).show();}
    private void recalculate(String targetType,String targetId){RestaurantRatingAggregator.recalculate(targetType,targetId,new RestaurantRatingAggregator.Completion(){public void onSuccess(double rating,long count){Toast.makeText(AdminReviewsActivity.this,R.string.admin_review_update_success,Toast.LENGTH_SHORT).show();load();}public void onFailure(@NonNull Exception e){setLoading(false);failed();}});}
    private void setLoading(boolean v){binding.progressAdminReviews.setVisibility(v?View.VISIBLE:View.GONE);binding.rvAdminReviews.setEnabled(!v);} private void failed(){Toast.makeText(this,R.string.admin_review_update_error,Toast.LENGTH_LONG).show();}
    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder>{@NonNull public Holder onCreateViewHolder(@NonNull ViewGroup p,int t){return new Holder(ItemAdminReviewBinding.inflate(LayoutInflater.from(p.getContext()),p,false));}public void onBindViewHolder(@NonNull Holder h,int p){h.bind(shown.get(p));}public int getItemCount(){return shown.size();}
        final class Holder extends RecyclerView.ViewHolder{final ItemAdminReviewBinding item;final ReviewImageAdapter images;Holder(ItemAdminReviewBinding i){super(i.getRoot());item=i;images=new ReviewImageAdapter((position,urls)->startActivity(ImageViewerActivity.createIntent(AdminReviewsActivity.this,new ArrayList<>(urls),position)));item.rvAdminReviewImages.setLayoutManager(new LinearLayoutManager(itemView.getContext(),RecyclerView.HORIZONTAL,false));item.rvAdminReviewImages.setAdapter(images);}void bind(Review r){Profile p=users.get(r.userId);item.tvAdminReviewAuthor.setText(p==null?r.userId:p.name);Glide.with(itemView).load(CloudinaryImageUtils.thumbnailUrl(p==null?null:p.avatar)).placeholder(R.drawable.ic_person_placeholder).error(R.drawable.ic_person_placeholder).thumbnail(0.25f).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).skipMemoryCache(false).circleCrop().into(item.ivAdminReviewAvatar);item.tvAdminReviewDate.setText(r.createdAt==null?"":DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(r.createdAt.toDate()));item.tvAdminReviewRestaurant.setText(restaurants.getOrDefault(r.restaurantId,r.restaurantId));item.tvAdminReviewContent.setText(r.content);item.ratingAdminReview.setRating((float)r.rating);item.tvAdminReviewStatus.setText("approved".equals(r.status)?R.string.review_status_approved:"rejected".equals(r.status)?R.string.review_status_rejected:R.string.review_status_pending_moderation);
            boolean isEnt = "entertainment".equals(restaurantTypes.get(r.restaurantId));
            item.tvAdminFoodLabel.setText((isEnt ? "Trải nghiệm: " : "Đồ ăn: ") + r.foodRating);
            item.tvAdminSpaceLabel.setText("Không gian: " + r.spaceRating);
            item.tvAdminServiceLabel.setText("Dịch vụ: " + r.serviceRating);
            item.tvAdminPriceLabel.setText("Giá: " + r.priceRating);
            images.submitList(r.imageUrls);item.rvAdminReviewImages.setVisibility(r.imageUrls.isEmpty()?View.GONE:View.VISIBLE);item.btnAdminApprove.setEnabled(!"approved".equals(r.status));item.btnAdminReject.setEnabled(!"rejected".equals(r.status));item.btnAdminApprove.setOnClickListener(v->approve(r));item.btnAdminReject.setOnClickListener(v->reject(r));item.btnAdminDelete.setOnClickListener(v->delete(r));}}
    }
    private static final class Review{final String id,restaurantId,targetType,userId,content,status;final double rating,foodRating,spaceRating,serviceRating,priceRating;final Timestamp createdAt;final List<String> imageUrls=new ArrayList<>();Review(DocumentSnapshot d){id=d.getId();String target=d.getString("targetId");String ent=d.getString("entertainmentId");String food=d.getString("restaurantId");restaurantId=target!=null?target:ent!=null?ent:food;targetType=value(d.getString("targetType"),ent!=null?"entertainment":"food");userId=d.getString("userId");content=d.getString("content");status=d.getString("status");Double x=d.getDouble("rating");rating=x==null?0:x;Double f=d.getDouble("foodRating");foodRating=f==null?0:f;Double sp=d.getDouble("spaceRating");spaceRating=sp==null?0:sp;Double sv=d.getDouble("serviceRating");serviceRating=sv==null?0:sv;Double pr=d.getDouble("priceRating");priceRating=pr==null?0:pr;createdAt=d.getTimestamp("createdAt");Object raw=d.get("imageUrls");if(raw instanceof List)for(Object v:(List<?>)raw)if(v instanceof String)imageUrls.add((String)v);}}
    private static final class Profile{final String name,avatar;Profile(String n,String a){name=n==null||n.trim().isEmpty()?"Người dùng":n;avatar=a;}}
    private static String value(String value,String fallback){return value==null||value.trim().isEmpty()?fallback:value;}
}
